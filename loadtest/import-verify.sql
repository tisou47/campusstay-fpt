-- Hậu kiểm sau một lượt nhập sinh viên (lát 33, đặc tả mục 4.2). Dùng: psql -v expected=<số sinh viên ảo phải có>.
-- Đạt khi mọi dòng vi phạm bằng 0. Dấu vân tay đổi nghĩa là có dòng được tạo hay sửa.
\set ON_ERROR_STOP on
WITH stu AS (SELECT * FROM students WHERE email LIKE 'nhap%@loadtest.invalid'),
acc AS (SELECT * FROM users WHERE email LIKE 'nhap%@loadtest.invalid')
SELECT 'students_not_expected' AS "check", abs((SELECT count(*) FROM stu) - :expected)::text AS violations
UNION ALL SELECT 'accounts_not_expected', abs((SELECT count(*) FROM stu JOIN acc ON acc.student_id = stu.id
    AND acc.email = stu.email AND acc.roles = ARRAY['STUDENT'] AND acc.enabled) - :expected)::text
UNION ALL SELECT 'accounts_extra', abs((SELECT count(*) FROM acc) - :expected)::text
UNION ALL SELECT 'code_twice', count(*)::text FROM (SELECT student_code FROM stu GROUP BY student_code HAVING count(*) > 1) x
UNION ALL SELECT 'info: dấu vân tay', md5((SELECT coalesce(string_agg(stu::text, '|' ORDER BY id), '') FROM stu)
    || (SELECT coalesce(string_agg(acc::text, '|' ORDER BY id), '') FROM acc));
