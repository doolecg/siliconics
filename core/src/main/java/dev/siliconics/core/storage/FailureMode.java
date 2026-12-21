package dev.siliconics.core.storage;

/**
 * The server's drive failure setting. RECOVERABLE keeps the contents of a failed drive or offline array
 * until it is repaired. PERMANENT destroys them once the array is past its tolerance.
 */
public enum FailureMode { OFF, RECOVERABLE, PERMANENT }
