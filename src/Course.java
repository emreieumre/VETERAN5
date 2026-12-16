public record Course(String courseId, String title) {
    public Course { courseId = Checks.required(courseId, "courseId"); title = Checks.required(title, "title"); }
    public String getId() { return courseId; }
    public String getTitle() { return title; }
}
