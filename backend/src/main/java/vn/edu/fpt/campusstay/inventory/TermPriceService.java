package vn.edu.fpt.campusstay.inventory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.List;

/** Per-term room type prices (table term_room_prices, plain SQL: a composite-key join table). */
@Service
public class TermPriceService {

    public record RoomTypeRef(long id, String code, String name) {}

    private final JdbcClient jdbc;

    public TermPriceService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Active room types that have at least one room but no price in the term. */
    public List<RoomTypeRef> missingPriceRoomTypes(long termId) {
        return jdbc.sql("""
                        SELECT rt.id, rt.code, rt.name FROM room_types rt
                        WHERE rt.active
                          AND EXISTS (SELECT 1 FROM rooms r WHERE r.room_type_id = rt.id)
                          AND NOT EXISTS (SELECT 1 FROM term_room_prices p WHERE p.term_id = ? AND p.room_type_id = rt.id)
                        ORDER BY rt.code""")
                .param(termId).query(RoomTypeRef.class).list();
    }
}
