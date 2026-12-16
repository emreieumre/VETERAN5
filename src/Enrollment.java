public record Enrollment(String studentId, String courseId) {
    public Enrollment { studentId = Checks.required(studentId, "studentId"); courseId = Checks.required(courseId, "courseId"); }
    public String getStudentId() { return studentId; }
    public String getCourseId() { return courseId; }
}
