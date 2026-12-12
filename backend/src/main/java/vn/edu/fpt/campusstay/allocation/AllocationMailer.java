package vn.edu.fpt.campusstay.allocation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.BackgroundMail;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.util.List;
import java.util.stream.Collectors;

/** "Kết quả xếp phòng" email and in-app notification, sent after the booking transaction committed. A failure is only logged (spec §5). */
@Component
class AllocationMailer {

    private static final Logger log = LoggerFactory.getLogger(AllocationMailer.class);

    private final MyRoomService rooms;
    private final BackgroundMail mail;
    private final NotificationService notifications;
    private final String from;

    AllocationMailer(MyRoomService rooms, BackgroundMail mail, NotificationService notifications,
                     @Value("${app.otp.mail-from}") String from) {
        this.rooms = rooms;
        this.mail = mail;
        this.notifications = notifications;
        this.from = from;
    }

    void sendResults(List<Long> applicationIds) {
        for (long id : applicationIds) {
            try {
                rooms.placedByApplication(id).ifPresent(this::send);
            } catch (RuntimeException e) { // the bookings are committed already: never turn this into an error
                log.error("Could not send the allocation result of application {}", id, e);
            }
        }
    }

    private void send(MyRoomService.Placed p) {
        List<MyRoomService.Roommate> mates = rooms.roommates(p.roomId(), p.termId(), p.studentId());
        String names = mates.isEmpty() ? "(hiện chưa có ai)"
                : mates.stream().map(m -> "- " + m.fullName()).collect(Collectors.joining("\n"));
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(p.email());
        m.setSubject("Kết quả xếp phòng CampusStay — kỳ " + p.termName());
        m.setText("""
                Chào %s,

                Bạn đã được xếp phòng ký túc xá kỳ %s:
                - Tòa: %s
                - Phòng: %s
                - Giường: %s

                Bạn cùng phòng:
                %s

                Xem chi tiết tại mục "Phòng của tôi" trên CampusStay.""".formatted(p.fullName(), p.termName(),
                p.buildingName(), p.roomNumber(), p.bedLabel(), names));
        mail.send(m);
        notifications.inApp(p.studentId(), "Kết quả xếp phòng kỳ " + p.termName(), "Bạn được xếp vào " + p.buildingName()
                + ", phòng " + p.roomNumber() + ", giường " + p.bedLabel() + ".");
    }
}
