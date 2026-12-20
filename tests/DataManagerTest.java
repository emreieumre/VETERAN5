import java.nio.file.*;
import java.util.Comparator;

/** Tests both CSV input formats and manual dataset editing. */
public class DataManagerTest {
    private static int passed;
    private static void check(boolean condition,String name) {
        if (!condition) throw new AssertionError(name);
        passed++;
        System.out.println("PASS: " + name);
    }

    public static void main(String[] args) throws Exception {
        DataManager manager=new DataManager();
        Path temp=Files.createTempDirectory("scheduler-test");
        try {
            Path rooms=temp.resolve("rooms.csv"), courses=temp.resolve("courses.csv"),
                    students=temp.resolve("students.csv"), attendance=temp.resolve("attendance.csv");
            Files.writeString(rooms,"roomId,capacity\nR1,2\nR2,10\n");
            Files.writeString(courses,"courseId,title\nC1,\"Algorithms, Design\"\nC2,Physics\n");
            Files.writeString(students,"studentId,name\nS1,Alice\nS2,Bob\n");
            Files.writeString(attendance,"studentId,courseId\nS1,C1\nS2,C1\nS1,C2\n");
            DataManager.Fileset files=new DataManager.Fileset(rooms,courses,students,attendance);
            check(manager.importFiles(files,null).success(),"Standard CSV import succeeds");
            DatasetSnapshot original=manager.snapshot();
            check(original.rooms().size()==2 && original.students().size()==2 && original.courses().size()==2,
                    "Correct record counts");
            check(original.exams().size()==2 && original.enrollments().size()==3,"Exams and enrollments loaded");
            check(original.courses().get("C1").title().equals("Algorithms, Design"),"Quoted comma parsed");
            Files.writeString(attendance,"studentId,courseId\nUNKNOWN,C1\n");
            check(!manager.importFiles(files,null).success() && manager.snapshot()==original,
                    "Bad attendance rejected without overwriting data");
            Files.writeString(attendance,"studentId,courseId\nS1,C1\nS2,C1\nS1,C2\n");
            check(!manager.importFiles(files,null,()->true).success() && manager.snapshot()==original,
                    "Cancelled import preserves the previous dataset");

            check(manager.applyEdit(new EditCommand(EditCommand.Kind.CLASSROOM,EditCommand.Action.UPDATE,
                    "R1",null,"5",false)).success(),"Classroom capacity editable");
            check(manager.snapshot().rooms().get("R1").capacity()==5 && original.rooms().get("R1").capacity()==2,
                    "Edits create a new snapshot");
            check(!manager.applyEdit(new EditCommand(EditCommand.Kind.CLASSROOM,EditCommand.Action.UPDATE,
                    "R1",null,"0",false)).success(),"Invalid capacity rejected");
            check(manager.applyEdit(new EditCommand(EditCommand.Kind.STUDENT,EditCommand.Action.ADD,
                    "S3",null,"Charlie",false)).success(),"Student can be added");
            check(!manager.applyEdit(new EditCommand(EditCommand.Kind.STUDENT,EditCommand.Action.ADD,
                    "S3",null,"Duplicate",false)).success(),"Duplicate student rejected");
            check(manager.applyEdit(new EditCommand(EditCommand.Kind.ENROLLMENT,EditCommand.Action.ADD,
                    "S3","C2",null,false)).success(),"New enrollment accepted");
            check(manager.snapshot().studentsFor("C2").contains("S3"),"Enrollment index updated");
            check(!manager.applyEdit(new EditCommand(EditCommand.Kind.COURSE,EditCommand.Action.DELETE,
                    "C1",null,null,false)).success(),"Deleting course requires confirmation");
            check(manager.applyEdit(new EditCommand(EditCommand.Kind.COURSE,EditCommand.Action.DELETE,
                            "C1",null,null,true)).success() &&
                            !manager.snapshot().exams().containsKey("EX-C1") && manager.snapshot().studentsFor("C1").isEmpty(),
                    "Course deletion removes exam and dependent enrollments");

            Path real=Path.of(args.length>0?args[0]:"tests/fixtures/instructor-data");
            check(manager.importFiles(new DataManager.Fileset(real.resolve("AllClassroomsAndTheirCapacities.csv"),
                            real.resolve("AllCourses.csv"),real.resolve("AllStudents.csv"),real.resolve("AllAttendanceLists.csv")),
                    null).success(),"Original instructor CSV formats imported");
            DatasetSnapshot d=manager.snapshot();
            check(d.rooms().size()==10 && d.courses().size()==20 && d.students().size()==250 && d.enrollments().size()==800,
                    "Correct instructor data counts");
        } finally {
            try (var files=Files.walk(temp)) {
                for(Path f:files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(f);
            }
        }
        System.out.println("DataManagerTest: "+passed+" passed");
    }
}
