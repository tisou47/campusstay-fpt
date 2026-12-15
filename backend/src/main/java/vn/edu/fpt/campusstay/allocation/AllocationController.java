package vn.edu.fpt.campusstay.allocation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;
import java.util.Map;

/** Allocation for staff (any staff reads, the dorm manager writes) and "Phòng của tôi" for students. */
@RestController
@RequestMapping("/api/v1")
public class AllocationController {

    public record AssignRequest(@NotNull Long bedSpaceId) {}

    private final AllocationService service;
    private final MyRoomService myRoom;
    private final SurveyService survey;
    private final ExplanationService explanations;

    public AllocationController(AllocationService service, MyRoomService myRoom, SurveyService survey,
                                ExplanationService explanations) {
        this.service = service;
        this.myRoom = myRoom;
        this.survey = survey;
        this.explanations = explanations;
    }

    @PostMapping("/admin/terms/{id}/allocation-batches")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    AllocationService.BatchView preview(@PathVariable long id, @RequestBody(required = false) AllocationService.PreviewRequest r) {
        return service.preview(id, r == null ? new AllocationService.PreviewRequest(null, null, null) : r, CurrentUser.id());
    }

    @GetMapping("/admin/terms/{id}/allocation-batches")
    List<AllocationService.BatchView> list(@PathVariable long id) {
        return service.list(id);
    }

    @GetMapping("/admin/allocation-batches/{id}")
    AllocationService.BatchView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping("/admin/allocation-batches/{id}/commit")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    AllocationService.BatchView commit(@PathVariable long id) {
        return service.commit(id, CurrentUser.id());
    }

    @PostMapping("/admin/allocation-batches/{id}/discard")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    AllocationService.BatchView discard(@PathVariable long id) {
        return service.discard(id);
    }

    /** Manager only: a new answer costs money. {@code explanation} is null when the AI gave none. */
    @PostMapping("/admin/allocation-batches/{id}/rooms/{roomId}/explanation")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    ExplanationService.View explain(@PathVariable long id, @PathVariable long roomId) {
        return explanations.explain(id, roomId);
    }

    @PostMapping("/admin/applications/{id}/assign")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    Map<String, Object> assign(@PathVariable long id, @Valid @RequestBody AssignRequest r) {
        service.assign(id, r.bedSpaceId());
        return Map.of("applicationId", id, "status", "ALLOCATED");
    }

    @GetMapping("/admin/applications/{id}/assignable-beds")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    List<AllocationService.AssignableBed> assignableBeds(@PathVariable long id) {
        return service.assignableBeds(id);
    }

    @GetMapping("/me/room")
    MyRoomService.MyRoom room(@RequestParam(required = false) Long termId) {
        return myRoom.myRoom(survey.currentStudentId(), termId);
    }
}
