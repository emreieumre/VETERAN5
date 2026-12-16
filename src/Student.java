public record Student(String studentId, String name) {
    public Student { studentId = Checks.required(studentId, "studentId"); name = Checks.required(name, "name"); }
    public String getId() { return studentId; }
    public String getName() { return name; }
}
