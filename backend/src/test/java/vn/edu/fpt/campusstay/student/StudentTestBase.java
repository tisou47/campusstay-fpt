package vn.edu.fpt.campusstay.student;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import vn.edu.fpt.campusstay.IntegrationTest;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.settings.SettingKey;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Starts every test without students (and their accounts and OTP codes), default code pattern, calls as a manager. */
abstract class StudentTestBase extends IntegrationTest {

    static final String API = "/api/v1";

    @Autowired
    JdbcClient jdbc;

    String manager;

    @BeforeEach
    void resetStudents() {
        jdbc.sql("TRUNCATE bookings, room_applications, roommate_groups CASCADE").update();
        jdbc.sql("DELETE FROM users WHERE student_id IS NOT NULL").update();
        jdbc.sql("DELETE FROM students").update();
        jdbc.sql("DELETE FROM users WHERE email = ?").param("boss@fpt.edu.vn").update(); // staff account some tests add
        jdbc.sql("UPDATE system_settings SET value = ? WHERE key = ?")
                .params(SettingKey.STUDENT_CODE_PATTERN.defaultValue(), SettingKey.STUDENT_CODE_PATTERN.name()).update();
        org.mockito.Mockito.reset(mailSender);
        manager = bearer(Role.DORM_MANAGER);
    }

    ResultActions call(String token, String method, String path, String json) throws Exception {
        var request = switch (method) {
            case "GET" -> get(API + path);
            case "POST" -> post(API + path);
            case "PUT" -> put(API + path);
            default -> delete(API + path);
        };
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        if (token != null) {
            request.header("Authorization", token);
        }
        return mvc.perform(request);
    }

    static String studentJson(String code, String email, String status) {
        return """
                {"studentCode":"%s","fullName":"Nguyễn Văn An","email":"%s","gender":"MALE","academicStatus":"%s"}"""
                .formatted(code, email, status);
    }

    long createStudent(String code, String email) throws Exception {
        return id(call(manager, "POST", "/admin/students", studentJson(code, email, "ACTIVE"))
                .andExpect(status().isCreated()));
    }

    static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }
}
