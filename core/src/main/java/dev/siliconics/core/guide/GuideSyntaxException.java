package dev.siliconics.core.guide;

/** A page that uses something the guidebook does not know. The message starts with the file and the line. */
public final class GuideSyntaxException extends IllegalArgumentException {
    public GuideSyntaxException(String file, int line, String problem) { super(file + ":" + line + ": " + problem); }
}
