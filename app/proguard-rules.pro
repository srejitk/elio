# Add a rule here only when R8 reports a missing class or a release-only crash shows one is needed.
# kotlinx.serialization, Room, WorkManager and Health Connect ship their own consumer rules.

# Stack traces from release builds stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Debug, verbose and info lines are for development only: release builds drop them (warnings and errors stay, and
# carry no health data).
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
