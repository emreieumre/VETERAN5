import java.util.Map;
import java.util.Set;


public class ConstraintCheckerTest {
    private static int passed;
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        passed++;
        System.out.println("PASS: " + name);
    }

    public static void main(String[] args) {
        Student alice = new Student("S1", "Alice");
        Student bob = new Student("S2", "Bob");
        Exam math = new Exam("E1", "C1");
        Exam physics = new Exam("E2", "C2");
        Exam programming = new Exam("E3", "C3");
        Exam history = new Exam("E4", "C4");
        Classroom roomA = new Classroom("R1", 2);
        Classroom roomB = new Classroom("R2", 2);
        Classroom smallRoom = new Classroom("R3", 1);
        DatasetSnapshot data = new DatasetSnapshot(
                Map.of("S1",alice,"S2",bob),
                Map.of("C1",new Course("C1","Math"),"C2",new Course("C2","Physics"),
                        "C3",new Course("C3","Programming"),"C4",new Course("C4","History")),
                Map.of("R1",roomA,"R2",roomB,"R3",smallRoom),
                Map.of("E1",math,"E2",physics,"E3",programming,"E4",history),
                Set.of(new Enrollment("S1","C1"),new Enrollment("S2","C1"),
                        new Enrollment("S1","C2"),new Enrollment("S1","C3")), 1);
        PlanningConfig config = PlanningConfig.forDays(3,data);
        ConstraintChecker checker = new ConstraintChecker();
        ConstraintChecker.State state = new ConstraintChecker.State(data,config);
        TimeSlot first = config.slot("D1S1");
        TimeSlot second = config.slot("D1S2");
        TimeSlot third = config.slot("D1S3");

        check(!checker.canAssign(math,smallRoom,first,state),"Insufficient capacity rejected");
        check(checker.canAssign(math,roomA,first,state),"Exact classroom capacity accepted");
        state.assign(math,roomA,first);
        check(!checker.canAssign(math,roomB,second,state),"Duplicate exam rejected");
        check(!checker.canAssign(history,roomA,first,state),"Occupied room rejected");
        check(checker.canAssign(history,roomB,first,state),"Independent simultaneous exam accepted");
        check(!checker.canAssign(physics,roomB,first,state),"Student time clash rejected");
        check(!checker.canAssign(physics,roomB,config.slot("D2S1"),state),"Consecutive-day exam rejected");
        check(checker.canAssign(physics,roomA,second,state),"Second exam on the same day accepted");
        state.assign(physics,roomA,second);
        check(!checker.canAssign(programming,roomB,third,state),"Third exam on same day rejected");
        check(checker.canAssign(programming,roomA,config.slot("D3S1"),state),"Exam after a free day accepted");
        check(!checker.canAssign(history,new Classroom("UNKNOWN",20),third,state),"Unknown room rejected");
        state.undo(physics,roomA,second);
        check(checker.canAssign(programming,roomA,second,state),"Undo makes the slot available again");
        state.undo(math,roomA,first);
        check(state.assignments().isEmpty(),"All assignments removed after undo");
        state.assign(programming,roomA,config.slot("D3S1"));
        check(!checker.canAssign(physics,roomB,config.slot("D2S1"),state),"Adjacent previous day also rejected");
        state.undo(programming,roomA,config.slot("D3S1"));
        check(state.assignments().isEmpty(),"Checker state restored");
        System.out.println("ConstraintCheckerTest: " + passed + " passed");
    }
}
