Unicode true
!include "MUI2.nsh"
!include "x64.nsh"
!include "LogicLib.nsh"
!include "WinVer.nsh"
!define PROD "BotConstructor"
!define REGKEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\BotConstructor"
Name "BotConstructor 1.2 (${ARCH})"
OutFile "${OUTFILE}"
InstallDir "$LOCALAPPDATA\Programs\BotConstructor"
RequestExecutionLevel user
ManifestDPIAware true
SetCompressor /FINAL zlib
SetDatablockOptimize on
SetOverwrite on
BrandingText "BotConstructor 1.2"
VIProductVersion 1.2.0.0
VIAddVersionKey "ProductName" "BotConstructor"
VIAddVersionKey "FileVersion" "1.2.0"
VIAddVersionKey "ProductVersion" "1.2.0"
VIAddVersionKey "FileDescription" "BotConstructor Setup (${ARCH})"
VIAddVersionKey "LegalCopyright" "BotConstructor Contributors"
!define MUI_ICON "${STAGE}/app_icon.ico"
!define MUI_UNICON "${STAGE}/app_icon.ico"
!define MUI_ABORTWARNING
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\BotConstructor.exe"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "Russian"
LangString WrongArch ${LANG_ENGLISH} "This installer requires a compatible Windows 10/11 system. Choose the Universal installer for automatic detection."
LangString WrongArch ${LANG_RUSSIAN} "Нужна совместимая версия Windows 10 или 11. Для автоматического выбора архитектуры откройте установщик Universal."
LangString CloseApp ${LANG_ENGLISH} "Close BotConstructor before installing or removing it."
LangString CloseApp ${LANG_RUSSIAN} "Перед установкой или удалением закройте BotConstructor."
Function .onInit
  ${IfNot} ${AtLeastWin10}
    MessageBox MB_ICONSTOP|MB_OK "$(WrongArch)" /SD IDOK
    Abort
  ${EndIf}
  ${If} ${IsNativeARM64}
    !if "${ARCH}" == "x64"
      MessageBox MB_ICONSTOP|MB_OK "$(WrongArch)" /SD IDOK
      Abort
    !endif
  ${ElseIf} ${IsNativeAMD64}
    !if "${ARCH}" == "ARM64"
      MessageBox MB_ICONSTOP|MB_OK "$(WrongArch)" /SD IDOK
      Abort
    !endif
  ${Else}
    MessageBox MB_ICONSTOP|MB_OK "$(WrongArch)" /SD IDOK
    Abort
  ${EndIf}
FunctionEnd
!macro CheckInUse
  IfFileExists "$INSTDIR\runtime\bin\server\jvm.dll" 0 ready
  ClearErrors
  Rename "$INSTDIR\runtime\bin\server\jvm.dll" "$INSTDIR\runtime\bin\server\jvm.update"
  IfErrors inUse
  Rename "$INSTDIR\runtime\bin\server\jvm.update" "$INSTDIR\runtime\bin\server\jvm.dll"
  IfErrors inUse ready
  inUse:
  MessageBox MB_ICONSTOP|MB_OK "$(CloseApp)" /SD IDOK
  Abort
  ready:
!macroend
!macro Runtime CPU
  SetOutPath "$INSTDIR"
  File "${STAGE}/${CPU}/BotConstructor.exe"
  SetOutPath "$INSTDIR\native"
  File /r "${STAGE}/${CPU}/native/*"
  SetOutPath "$INSTDIR\runtime"
  File /r "${STAGE}/${CPU}/runtime/*"
!macroend
Section "BotConstructor"
  SetShellVarContext current
  StrCpy $INSTDIR "$LOCALAPPDATA\Programs\BotConstructor"
  !insertmacro CheckInUse
  IfFileExists "$INSTDIR\Uninstall.exe" 0 newVersion
  RMDir /r "$INSTDIR\lib"
  RMDir /r "$INSTDIR\runtime"
  RMDir /r "$INSTDIR\native"
  newVersion:
  SetOutPath "$INSTDIR\lib"
  File /r "${STAGE}/lib/*"
  !if "${ARCH}" == "Universal"
    ${If} ${IsNativeARM64}
      !insertmacro Runtime arm64
    ${Else}
      !insertmacro Runtime x64
    ${EndIf}
  !else if "${ARCH}" == "ARM64"
    !insertmacro Runtime arm64
  !else
    !insertmacro Runtime x64
  !endif
  SetOutPath "$INSTDIR"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateShortCut "$DESKTOP\BotConstructor.lnk" "$INSTDIR\BotConstructor.exe"
  CreateShortCut "$SMPROGRAMS\BotConstructor.lnk" "$INSTDIR\BotConstructor.exe"
  WriteRegStr HKCU "${REGKEY}" "DisplayName" "BotConstructor"
  WriteRegStr HKCU "${REGKEY}" "DisplayVersion" "1.2.0"
  WriteRegStr HKCU "${REGKEY}" "DisplayIcon" "$INSTDIR\BotConstructor.exe"
  WriteRegStr HKCU "${REGKEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${REGKEY}" "Publisher" "BotConstructor"
  WriteRegStr HKCU "${REGKEY}" "UninstallString" '$\"$INSTDIR\Uninstall.exe$\"'
  WriteRegDWORD HKCU "${REGKEY}" "NoModify" 1
  WriteRegDWORD HKCU "${REGKEY}" "NoRepair" 1
SectionEnd
Section "Uninstall"
  SetShellVarContext current
  StrCpy $INSTDIR "$LOCALAPPDATA\Programs\BotConstructor"
  !insertmacro CheckInUse
  Delete "$DESKTOP\BotConstructor.lnk"
  Delete "$SMPROGRAMS\BotConstructor.lnk"
  Delete "$INSTDIR\BotConstructor.exe"
  RMDir /r "$INSTDIR\lib"
  RMDir /r "$INSTDIR\native"
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "${REGKEY}"
SectionEnd
