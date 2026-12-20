import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;

/** Owns the active dataset. A failed import/edit never changes its contents or revision. */
public final class DataManager {
    public record Fileset(Path classrooms, Path courses, Path students, Path attendance) {}
    private DatasetSnapshot active = DatasetSnapshot.empty();
    public synchronized DatasetSnapshot snapshot() { return active; }
    public ImportResult importFiles(Fileset files, PlanningConfig config) { return importFiles(files, config, () -> false); }
    public ImportResult importFiles(Fileset files, PlanningConfig config, BooleanSupplier cancelled) {
        long baseline = snapshot().revision();
        Map<String, Student> students = new LinkedHashMap<>(); Map<String, Course> courses = new LinkedHashMap<>();
        Map<String, Classroom> rooms = new LinkedHashMap<>(); Map<String, Exam> exams = new LinkedHashMap<>(); Set<Enrollment> enrollments = new LinkedHashSet<>();
        List<String> errors = new ArrayList<>();
        read(files.classrooms(), errors, new String[]{"roomId", "capacity"}, a -> { Classroom r = new Classroom(a[0], Integer.parseInt(a[1])); insert(rooms, r.roomId(), r); });
        read(files.courses(), errors, new String[]{"courseId", "title"}, a -> { Course c = new Course(a[0], a[1]); insert(courses, c.courseId(), c); });
        read(files.students(), errors, new String[]{"studentId", "name"}, a -> { Student s = new Student(a[0], a[1]); insert(students, s.studentId(), s); });
        read(files.attendance(), errors, new String[]{"studentId", "courseId"}, courses.keySet(), a -> {
            Enrollment e = new Enrollment(a[0], a[1]);
            if (!students.containsKey(e.studentId())) throw new IllegalArgumentException("Unknown studentId: " + e.studentId());
            if (!courses.containsKey(e.courseId())) throw new IllegalArgumentException("Unknown courseId: " + e.courseId());
            if (!enrollments.add(e)) throw new IllegalArgumentException("Duplicate enrollment: " + e);
        });
        for (Course c : courses.values()) { Exam e = new Exam(defaultExamId(c.courseId()), c.courseId()); exams.put(e.examId(), e); }
        DatasetSnapshot staged = new DatasetSnapshot(students, courses, rooms, exams, enrollments, baseline+1);
        errors.addAll(config == null ? staged.validate() : config.validate(staged));
        synchronized (this) {
            if (cancelled.getAsBoolean()) errors.add("Import cancelled.");
            if (active.revision() != baseline) errors.add("Dataset changed during import; try again.");
            if (!errors.isEmpty()) return new ImportResult(false, active.revision(), errors);
            active = staged; return new ImportResult(true, active.revision(), List.of());
        }
    }
    private static String defaultExamId(String courseId) { return "EX-" + courseId; }
    private static <T> void insert(Map<String,T> map, String id, T value) {
        if (map.putIfAbsent(id, value) != null) throw new IllegalArgumentException("Duplicate ID: " + id);
    }
    private static void read(Path path, List<String> errors, String[] fields, Consumer<String[]> consume) {
        read(path, errors, fields, Set.of(), consume);
    }
    private static void read(Path path, List<String> errors, String[] fields, Set<String> knownCourses, Consumer<String[]> consume) {
        if (path == null) { errors.add("Missing CSV file for " + String.join(", ", fields)); return; }
        try {
            List<CsvReader.Row> rows = CsvReader.readDataset(path, fields, knownCourses);
            if (rows.isEmpty()) throw new IllegalArgumentException("Missing header.");
            List<String> header = rows.get(0).values(); Map<String,Integer> index = new HashMap<>();
            for (int i = 0; i < header.size(); i++) {
                String key = header.get(i).toLowerCase(Locale.ROOT);
                if (index.putIfAbsent(key, i) != null) throw new IllegalArgumentException("Duplicate header: " + key);
            }
            int[] columns = new int[fields.length];
            for (int i = 0; i < fields.length; i++) {
                Integer col = index.get(fields[i].toLowerCase(Locale.ROOT));
                if (col == null) throw new IllegalArgumentException("Missing header: " + fields[i]); columns[i] = col;
            }
            for (int r = 1; r < rows.size(); r++) {
                CsvReader.Row row = rows.get(r);
                try {
                    if (row.values().size() != header.size()) throw new IllegalArgumentException("Expected " + header.size() + " columns.");
                    String[] values = new String[fields.length];
                    for (int i = 0; i < fields.length; i++) values[i] = Checks.required(row.values().get(columns[i]), fields[i]);
                    consume.accept(values);
                } catch (RuntimeException ex) { errors.add(path.getFileName() + ", row " + row.line() + ": " + ex.getMessage()); }
            }
        } catch (Exception ex) { errors.add(path.getFileName() + ": " + ex.getMessage()); }
    }
    public synchronized EditResult applyEdit(EditCommand command) {
        Map<String, Student> students = new HashMap<>(active.students()); Map<String, Course> courses = new HashMap<>(active.courses());
        Map<String, Classroom> rooms = new HashMap<>(active.rooms()); Map<String, Exam> exams = new HashMap<>(active.exams()); Set<Enrollment> enrollments = new HashSet<>(active.enrollments());
        String id = command.id(); boolean delete = command.action() == EditCommand.Action.DELETE;
        try {
            switch (command.kind()) {
                case STUDENT -> {
                    if (delete) {
                        if (enrollments.stream().anyMatch(e -> e.studentId().equals(id)) && !command.cascade()) throw new IllegalArgumentException("Student has enrollments; confirm dependent deletion.");
                        change(students, command, null); enrollments.removeIf(e -> e.studentId().equals(id));
                    } else change(students, command, new Student(id, command.value()));
                }
                case COURSE -> {
                    if (delete) {
                        if ((enrollments.stream().anyMatch(e -> e.courseId().equals(id)) || exams.values().stream().anyMatch(e -> e.courseId().equals(id))) && !command.cascade()) throw new IllegalArgumentException("Course has dependent enrollments/exam; confirm deletion.");
                        change(courses, command, null); enrollments.removeIf(e -> e.courseId().equals(id)); exams.values().removeIf(e -> e.courseId().equals(id));
                    } else {
                        change(courses, command, new Course(id, command.value()));
                        if (command.action() == EditCommand.Action.ADD) { Exam e = new Exam(defaultExamId(id), id); insert(exams, e.examId(), e); }
                    }
                }
                case CLASSROOM -> change(rooms, command, delete ? null : new Classroom(id, Integer.parseInt(command.value().trim())));
                case EXAM -> change(exams, command, delete ? null : new Exam(id, command.value()));
                case ENROLLMENT -> {
                    Enrollment e = new Enrollment(id, command.secondId());
                    switch (command.action()) {
                        case ADD -> { if (!enrollments.add(e)) throw new IllegalArgumentException("Enrollment already exists."); }
                        case DELETE -> { if (!enrollments.remove(e)) throw new IllegalArgumentException("Enrollment does not exist."); }
                        case UPDATE -> {
                            if (!enrollments.remove(e)) throw new IllegalArgumentException("Enrollment does not exist.");
                            if (!enrollments.add(new Enrollment(id, command.value()))) throw new IllegalArgumentException("Enrollment already exists.");
                        }
                    }
                }
            }
            DatasetSnapshot staged = new DatasetSnapshot(students, courses, rooms, exams, enrollments, active.revision()+1);
            List<String> errors = staged.validate(); if (!errors.isEmpty()) return new EditResult(false, active.revision(), errors);
            active = staged; return new EditResult(true, active.revision(), List.of());
        } catch (RuntimeException e) { return new EditResult(false, active.revision(), List.of(String.valueOf(e.getMessage()))); }
    }
    private static <T> void change(Map<String,T> map, EditCommand command, T value) {
        String id = command.id();
        switch (command.action()) {
            case ADD -> insert(map, id, value);
            case UPDATE -> { if (!map.containsKey(id)) throw new IllegalArgumentException("Unknown ID: " + id); map.put(id, value); }
            case DELETE -> { if (map.remove(id) == null) throw new IllegalArgumentException("Unknown ID: " + id); }
        }
    }
}
