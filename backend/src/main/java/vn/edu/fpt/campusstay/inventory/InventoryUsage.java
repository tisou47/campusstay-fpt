package vn.edu.fpt.campusstay.inventory;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/**
 * The single place that decides whether beds are referenced by other records, which blocks deleting them.
 * Nothing references beds yet; slice 3 adds "has a booking" here and every delete rule follows.
 */
@Component
public class InventoryUsage {

    public Set<Long> referencedBedIds(Collection<Long> bedIds) {
        return Set.of();
    }
}
