package minetweaker;

public interface IUndoableAction
{
    void apply();

    boolean canUndo();

    void undo();

    String describe();

    String describeUndo();

    Object getOverrideKey();
}
