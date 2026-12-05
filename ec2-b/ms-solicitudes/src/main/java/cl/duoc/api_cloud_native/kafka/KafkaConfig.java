package cl.duoc.api_cloud_native.kafka;

import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.KafkaUtils;
import org.springframework.kafka.support.converter.StringJacksonJsonMessageConverter;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Configuracion de los consumidores Kafka.
 *
 * - El valor viaja como texto JSON y StringJacksonJsonMessageConverter lo convierte
 *   al DTO tipado que recibe cada @KafkaListener.
 * - AckMode.RECORD: el offset se confirma registro a registro, despues de procesarlo,
 *   asi CURRENT-OFFSET refleja exactamente lo procesado (medicion de lag).
 * - Fallos transitorios (ej. RDS no disponible): 3 reintentos cada 2 s y luego el
 *   registro se envia al topico de rechazos. Los JSON mal formados no se reintentan.
 */
@Configuration
public class KafkaConfig {

    @Value("${mesatech.kafka.topic.rechazos}")
    private String topicoRechazos;

    @Bean
    @SuppressWarnings("unchecked")
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<?, ?> consumerFactory,
            KafkaTemplate<String, String> kafkaTemplate,
            OperacionLogger operacion) {

        ConcurrentKafkaListenerContainerFactory<String, String> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory((ConsumerFactory<String, String>) consumerFactory);
        factory.setRecordMessageConverter(new StringJacksonJsonMessageConverter());
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        factory.setCommonErrorHandler(errorHandler(kafkaTemplate, operacion));
        return factory;
    }

    private DefaultErrorHandler errorHandler(KafkaTemplate<String, String> kafkaTemplate, OperacionLogger operacion) {
        DeadLetterPublishingRecoverer dlt = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (registro, ex) -> new TopicPartition(topicoRechazos, registro.partition()));

        ConsumerRecordRecoverer recuperador = (registro, ex) -> {
            operacion.consumoRegistro("ERROR", KafkaUtils.getConsumerGroupId(), registro,
                    "ENVIADO_A_RECHAZOS", "causa=" + causaRaiz(ex));
            dlt.accept(registro, ex);
        };

        DefaultErrorHandler handler = new DefaultErrorHandler(recuperador, new FixedBackOff(2000L, 3L));
        handler.setRetryListeners((registro, ex, intento) ->
                operacion.consumoRegistro("WARN", KafkaUtils.getConsumerGroupId(), registro,
                        "REINTENTO_" + intento, "causa=" + causaRaiz(ex)));
        return handler;
    }

    static String causaRaiz(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        String msg = t.getMessage() == null ? "" : t.getMessage();
        if (msg.length() > 200) {
            msg = msg.substring(0, 200);
        }
        return t.getClass().getSimpleName() + ": " + msg;
    }
}
