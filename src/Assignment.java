public record Assignment(String examId, String roomId, String slotId) {
    public Assignment { examId = Checks.required(examId, "examId"); roomId = Checks.required(roomId, "roomId"); slotId = Checks.required(slotId, "slotId"); }
}
