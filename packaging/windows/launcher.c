// Native launcher, built for both ARM64 and AMD64 using clang-cl or clang + lld-link.
// No shell. Paths always refer to the installation containing this executable.
typedef unsigned short WCHAR;
typedef unsigned long DWORD;
typedef void *HANDLE;
typedef struct {
    DWORD cb; WCHAR *reserved, *desktop, *title;
    DWORD x,y,w,h,cx,cy,fill,flags; unsigned short show, reservedSize;
    void *reserved2; HANDLE in, out, err;
} STARTUPINFO;
typedef struct { HANDLE process, thread; DWORD pid, tid; } PROCINFO;
#define IMPORT __declspec(dllimport)
IMPORT DWORD GetModuleFileNameW(HANDLE, WCHAR *, DWORD);
IMPORT int SetCurrentDirectoryW(const WCHAR *);
IMPORT int CreateProcessW(const WCHAR *, WCHAR *, void *, void *, int, DWORD, void *, const WCHAR *, STARTUPINFO *, PROCINFO *);
IMPORT int CloseHandle(HANDLE);
IMPORT int MessageBoxW(HANDLE, const WCHAR *, const WCHAR *, unsigned int);
IMPORT __declspec(noreturn) void ExitProcess(unsigned int);
static WCHAR path[32768];
static WCHAR cmd[] = L"\"runtime\\bin\\javaw.exe\" -Dfile.encoding=UTF-8 -Dskiko.library.path=native -cp \"lib\\*\" com.bot.telegram.constructor.desktop.MainKt";
static STARTUPINFO info;
static PROCINFO child;
void launch(void) {
    DWORD n = GetModuleFileNameW(0,path,32768);
    if (!n || n >= 32768) goto failure;
    while(n && path[n-1]!=L'\\') --n;
    if (!n) goto failure;
    path[n-1]=0;
    info.cb=sizeof info;
    if (!SetCurrentDirectoryW(path) || !CreateProcessW(L".\\runtime\\bin\\javaw.exe",cmd,0,0,0,0,0,path,&info,&child)) goto failure;
    CloseHandle(child.thread);
    CloseHandle(child.process);
    ExitProcess(0);
failure:
    MessageBoxW(0,L"Unable to start the bundled Java runtime. Please reinstall BotConstructor.",L"BotConstructor",0x10);
    ExitProcess(1);
}
