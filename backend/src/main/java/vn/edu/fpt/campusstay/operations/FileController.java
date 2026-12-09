package vn.edu.fpt.campusstay.operations;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;

import java.util.Map;
import java.util.UUID;

/** Photo upload (front-desk staff) and the only way to read one back: with an ownership check. */
@RestController
public class FileController {

    private final FileStorage files;
    private final UserAccountRepository users;

    public FileController(FileStorage files, UserAccountRepository users) {
        this.files = files;
        this.users = users;
    }

    @PostMapping("/api/v1/admin/files")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    Map<String, Object> upload(@RequestParam("file") MultipartFile file) {
        return Map.of("id", files.store(file));
    }

    @GetMapping("/api/v1/files/{id}")
    ResponseEntity<byte[]> download(@PathVariable UUID id) {
        // A student account carries its student id; staff accounts have none.
        Long studentId = users.findById(CurrentUser.id()).orElseThrow(BusinessException::notFound).getStudentId();
        FileStorage.StoredFile f = files.load(id, studentId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.contentType()))
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(f.bytes());
    }
}
