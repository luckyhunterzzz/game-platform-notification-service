package com.gameplatform.notificationservice.domain.event;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record HeroBetaReviewRequiredEvent(UUID eventId, OffsetDateTime createdAt, List<HeroItem> heroes) {

    public HeroBetaReviewRequiredEvent {
        if (eventId == null || createdAt == null || heroes == null || heroes.isEmpty()) {
            throw new IllegalArgumentException("Beta review requires eventId, createdAt and a non-empty hero list");
        }
        heroes = List.copyOf(heroes);
    }

    public record HeroItem(Long heroId, String heroName, String heroSlug, LocalDate releaseDate) {
        public HeroItem {
            if (heroId == null || heroId <= 0 || heroSlug == null || heroSlug.isBlank() || releaseDate == null) {
                throw new IllegalArgumentException("Beta review hero requires a positive ID, slug and release date");
            }
        }

        public String displayName() {
            return heroName == null || heroName.isBlank() ? heroSlug : heroName;
        }
    }
}
