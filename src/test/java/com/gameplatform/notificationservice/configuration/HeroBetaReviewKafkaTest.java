package com.gameplatform.notificationservice.configuration;

import com.gameplatform.notificationservice.domain.event.HeroBetaReviewRequiredEvent;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.serialization.Deserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HeroBetaReviewKafkaTest {
    private static final String TOPIC = "hero-beta-review-required";
    private Deserializer<HeroBetaReviewRequiredEvent> deserializer;

    @BeforeEach
    void setUp() {
        var factory = new KafkaConfig().heroBetaReviewRequiredKafkaListenerContainerFactory(new KafkaProperties());
        assertThat(factory.getContainerProperties().getAckMode()).isEqualTo(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        var consumerFactory = (DefaultKafkaConsumerFactory<String, HeroBetaReviewRequiredEvent>) factory.getConsumerFactory();
        deserializer = consumerFactory.getValueDeserializer();
    }

    @Test
    void readsContractFromMainServiceIgnoringProducerClassHeader() {
        String json = """
                {"eventId":"550e8400-e29b-41d4-a716-446655440000","createdAt":"2026-12-31T08:00:00Z",
                 "heroes":[{"heroId":1250,"heroName":"Астрид","heroSlug":"astrid","releaseDate":"2026-12-31"}]}
                """;
        RecordHeaders headers = new RecordHeaders();
        headers.add("__TypeId__", "com.gameplatform.mainservice.kafka.event.HeroBetaReviewRequiredEvent"
                .getBytes(StandardCharsets.UTF_8));
        var event = deserializer.deserialize(TOPIC, headers, json.getBytes(StandardCharsets.UTF_8));
        assertThat(event.eventId()).isEqualTo(UUID.fromString("550e8400-e29b-41d4-a716-446655440000"));
        assertThat(event.heroes()).singleElement().satisfies(hero -> {
            assertThat(hero.displayName()).isEqualTo("Астрид");
            assertThat(hero.releaseDate()).isEqualTo("2026-12-31");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{}", "[]", "[null]", "[{\"heroId\":-1}]"})
    void invalidBatchesAreRejectedBeforeSending(String heroes) {
        String json = """
                {"eventId":"550e8400-e29b-41d4-a716-446655440000","createdAt":"2026-12-31T08:00:00Z",
                 "heroes":%s}
                """.formatted(heroes);
        RecordHeaders headers = new RecordHeaders();
        assertThat(deserializer.deserialize(TOPIC, headers, json.getBytes(StandardCharsets.UTF_8))).isNull();
        assertThat(headers).isNotEmpty();
    }
}
