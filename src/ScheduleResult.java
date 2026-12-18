import java.util.List;
public record ScheduleResult(Status status, Schedule schedule, List<String> messages, long visitedNodes) {
    public enum Status { SUCCESS, INVALID_INPUT, INFEASIBLE, CANCELLED, ERROR }
    public ScheduleResult { messages = List.copyOf(messages); }
}
