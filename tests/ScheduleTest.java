import java.util.*;

/** Tests timetable filtering and independent validation of assignments. */
public class ScheduleTest {
    private static int passed;
    private static void check(boolean condition,String name) {
        if (!condition) throw new AssertionError(name);
        passed++;
        System.out.println("PASS: "+name);
    }
    private static boolean violation(Schedule s,DatasetSnapshot d,PlanningConfig cfg,String rule) {
        return s.validate(d,cfg).stream().anyMatch(v->v.rule().equals(rule));
    }

    public static void main(String[] args) {
        DatasetSnapshot data=new DatasetSnapshot(Map.of("S1",new Student("S1","Alice"),"S2",new Student("S2","Bob")),
                Map.of("C1",new Course("C1","Math"),"C2",new Course("C2","Physics"),"C3",new Course("C3","Java")),
                Map.of("R1",new Classroom("R1",2),"R2",new Classroom("R2",1)),
                Map.of("E1",new Exam("E1","C1"),"E2",new Exam("E2","C2"),"E3",new Exam("E3","C3")),
                Set.of(new Enrollment("S1","C1"),new Enrollment("S2","C1"),
                        new Enrollment("S1","C2"),new Enrollment("S1","C3")),1);
        PlanningConfig config=PlanningConfig.forDays(3,data);
        Assignment a=new Assignment("E1","R1","D1S1");
        Assignment b=new Assignment("E2","R2","D1S2");
        Assignment c=new Assignment("E3","R1","D3S1");
        Schedule valid=new Schedule(data,config,List.of(c,a,b));
        check(valid.validate(data,config).isEmpty(),"Valid timetable passes verification");
        check(valid.filter(new ScheduleQuery(null,null,null,null)).equals(List.of(a,b,c)),"Timetable sorted by day and time");
        check(valid.filter(new ScheduleQuery("S2",null,null,null)).equals(List.of(a)),"Student filter");
        check(valid.filter(new ScheduleQuery(null,"C2",null,null)).equals(List.of(b)),"Course filter");
        check(valid.filter(new ScheduleQuery(null,null,"R1",null)).equals(List.of(a,c)),"Classroom filter");
        check(valid.filter(new ScheduleQuery(null,null,null,config.dates().get(0))).equals(List.of(a,b)),"Day filter");
        check(valid.filter(new ScheduleQuery("S2","C2",null,null)).isEmpty(),"Combined filters");
        check(violation(new Schedule(data,config,List.of(a,b)),data,config,"C-04"),"Missing exam flagged");
        check(violation(new Schedule(data,config,List.of(a,a,b,c)),data,config,"C-04"),"Duplicate exam flagged");
        check(violation(new Schedule(data,config,List.of(new Assignment("E1","R2","D1S1"),b,c)),
                data,config,"C-03"),"Capacity violation flagged");
        check(violation(new Schedule(data,config,List.of(a,new Assignment("E2","R1","D1S1"),c)),
                data,config,"C-05"),"Room collision flagged");
        check(violation(new Schedule(data,config,List.of(a,new Assignment("E2","R2","D1S1"),c)),
                data,config,"OVERLAP"),"Student time collision flagged");
        check(violation(new Schedule(data,config,List.of(a,b,new Assignment("E3","R1","D2S1"))),
                data,config,"C-01"),"Consecutive exams flagged");
        check(violation(new Schedule(data,config,List.of(a,b,new Assignment("E3","R1","D1S3"))),
                data,config,"C-02"),"Third exam on same day flagged");
        DatasetSnapshot revised=new DatasetSnapshot(data.students(),data.courses(),data.rooms(),
                data.exams(),data.enrollments(),data.revision()+1);
        check(violation(valid,revised,config,"REVISION"),"Stale timetable flagged after an edit");
        System.out.println("ScheduleTest: "+passed+" passed");
    }
}
