package in.veyro.core;

import java.util.List;

/** The two things understanding needs from memory. */
public interface Memory {
    String meaningOf(String heard);
    boolean noteCorrection(String heard, String means);
    List<String> recall(String about, int limit);
}
