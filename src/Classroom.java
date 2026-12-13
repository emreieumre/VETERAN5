public record Classroom(String roomId, int capacity) {
    public Classroom { roomId = Checks.required(roomId, "roomId"); if (capacity <= 0) throw new IllegalArgumentException("Capacity must be positive."); }
    public String getId() { return roomId; }
    public int getCapacity() { return capacity; }
    public boolean canSeat(int count) { return count >= 0 && count <= capacity; }
}
