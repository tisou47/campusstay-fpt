package vn.edu.fpt.campusstay.common;

import org.springframework.data.domain.Page;

import java.util.List;

/** Stable JSON shape for paged lists (Spring's Page serializes its internals). */
public record PageResult<T>(List<T> items, long total, int page, int size) {

    public static <T> PageResult<T> of(Page<T> page) {
        return new PageResult<>(page.getContent(), page.getTotalElements(), page.getNumber(), page.getSize());
    }
}
