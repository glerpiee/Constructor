// The universal executable selects the matching runtime even when opened under Rosetta.
#include <mach-o/dyld.h>
#include <CoreFoundation/CoreFoundation.h>
#include <limits.h>
#include <stdlib.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#ifdef __arm64__
#define ARCH "arm64"
#else
#define ARCH "x64"
#endif
static int fail(void) {
    CFUserNotificationDisplayAlert(0, kCFUserNotificationStopAlertLevel, NULL, NULL, NULL,
        CFSTR("BotConstructor"), CFSTR("Cannot start the bundled Java runtime. Reinstall the complete application."),
        CFSTR("OK"), NULL, NULL, NULL);
    return 1;
}
int main(int argc, char **argv) {
    char exe[PATH_MAX], root[PATH_MAX];
    uint32_t size = sizeof exe;
    if (_NSGetExecutablePath(exe, &size) || !realpath(exe, root)) return fail();
    char *slash = strrchr(root, '/');
    if (!slash) return fail();
    *slash = 0;
    if (!(slash = strrchr(root, '/'))) return fail();
    *slash = 0;
    char *java, *classpath, *icon, *skiko, *res;
    if (asprintf(&java, "%s/Resources/runtime-" ARCH "/bin/java", root) < 0 ||
        asprintf(&classpath, "%s/Resources/lib/*", root) < 0 ||
        asprintf(&skiko, "-Dskiko.library.path=%s/Resources/native", root) < 0 ||
        asprintf(&icon, "-Xdock:icon=%s/Resources/AppIcon.icns", root) < 0 ||
        asprintf(&res, "-Dcompose.application.resources.dir=%s/Resources", root) < 0) return fail();
    char *opts[] = { java, "-Xdock:name=BotConstructor", icon, skiko, res,
        "-Dfile.encoding=UTF-8", "-Dapple.awt.application.name=BotConstructor",
        "--add-exports=java.desktop/com.apple.eawt.event=ALL-UNNAMED",
        "-cp", classpath, "com.bot.telegram.constructor.desktop.MainKt" };
    unsigned n = sizeof opts / sizeof opts[0];
    char **args = calloc(argc + n, sizeof *args);
    if (!args) return fail();
    memcpy(args, opts, sizeof opts);
    for (int i=1; i<argc; ++i) args[n+i-1] = argv[i];
    execv(java, args);
    return fail();
}
