package ec.navispace.domain.catalog;

import java.math.BigInteger;

public record PageRequest(BigInteger page, int size) {
    public PageRequest {
        if (page.signum() < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("La página debe ser no negativa y el tamaño debe estar entre 1 y 100.");
        }
    }

    public long offset() {
        return page.multiply(BigInteger.valueOf(size)).min(BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
    }

    public long totalPages(long totalElements) {
        return Math.ceilDiv(totalElements, size);
    }
}
