package com.aryanmouli.evalharness;

/**
 * Pluggable model under test. Implementations take a prompt and return the
 * model's answer text. Swap in a real provider by implementing this one
 * method; the runner, scorer and reporter stay unchanged.
 */
public interface ModelAdapter {

    /** Short name shown in reports, e.g. "exact-demo". */
    String name();

    /** Returns the model's answer for one prompt. */
    String answer(String prompt) throws Exception;
}
