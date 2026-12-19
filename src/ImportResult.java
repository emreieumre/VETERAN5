import java.util.List;
public record ImportResult(boolean success, long revision, List<String> errors) {
    public ImportResult { errors = List.copyOf(errors); }
}
