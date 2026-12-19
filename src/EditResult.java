import java.util.List;
public record EditResult(boolean success, long revision, List<String> errors) {
    public EditResult { errors = List.copyOf(errors); }
}
