package ec.navispace.modules.institution.api;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * R03: published service listing ("Ficha de servicio publicada"), read by BC03 (Discovery).
 * BC04 (institutional management) owns the data. The rule identifiers cited in this package come
 * from the team's description; their wording is pending verification against the DDD.
 */
public interface PublishedServiceListings {
    /**
     * Empty if the space is hidden or unknown, or the service is not published and consultable
     * in it. A service can be consultable without a navigable destination (see {@code navigable}).
     */
    Optional<PublishedServiceListing> find(UUID spaceId, UUID serviceId);

    /**
     * RN-F03-04: only registered data is shown; unknown data is never presented as confirmed.
     * Therefore code, description, floorId, location, price and openingPeriods are nullable and
     * carry no default. promotions is never null (it can be empty).
     */
    record PublishedServiceListing(UUID id, String name, String code, String category, String description,
                                   UUID establishmentId, String establishmentName, UUID placeId, String placeName,
                                   UUID floorId, Location location, boolean navigable,
                                   Price price, List<OpeningPeriod> openingPeriods, List<Promotion> promotions) {
        public PublishedServiceListing {
            Objects.requireNonNull(id);
            Objects.requireNonNull(name);
            Objects.requireNonNull(category);
            Objects.requireNonNull(establishmentId);
            Objects.requireNonNull(establishmentName);
            Objects.requireNonNull(placeId);
            Objects.requireNonNull(placeName);
            openingPeriods = openingPeriods == null ? null : List.copyOf(openingPeriods);
            promotions = List.copyOf(promotions);
        }
    }

    /** WGS84 coordinates. A null location on the listing means it is not located. */
    record Location(double longitude, double latitude) {}

    /**
     * Exact decimal and ISO-4217 currency. An amount of 0.00 means registered as free; a null
     * Price on the listing means the price is unknown.
     */
    record Price(BigDecimal amount, String currency) {
        public Price {
            Objects.requireNonNull(amount);
            Objects.requireNonNull(currency);
        }
    }

    /**
     * Local time of the pilot (America/Guayaquil). A day with no period is "not informed", not
     * "closed". CLOSED periods have null opensAt and closesAt.
     */
    record OpeningPeriod(int dayOfWeek, int periodNo, PeriodType periodType,
                         LocalTime opensAt, LocalTime closesAt, boolean closesNextDay) {
        public OpeningPeriod {
            Objects.requireNonNull(periodType);
        }
    }

    enum PeriodType { OPEN, CLOSED }

    /**
     * RN-F04-04: promotions are always commercial content and are never mixed with the organic
     * ranking. The type itself means commercial. The description is nullable.
     */
    record Promotion(UUID id, String title, String description) {
        public Promotion {
            Objects.requireNonNull(id);
            Objects.requireNonNull(title);
        }
    }
}
