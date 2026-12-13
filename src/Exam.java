public record Exam(String examId, String courseId) {
    public Exam { examId = Checks.required(examId, "examId"); courseId = Checks.required(courseId, "courseId"); }
    public String getId() { return examId; }
    public String getCourseId() { return courseId; }
}
