[Setup]
AppName=UNCAP
AppVersion=1.2.0
AppPublisher=UNCAP
DefaultDirName={autopf}\UNCAP
DefaultGroupName=UNCAP
OutputDir=..\..\release
OutputBaseFilename=UNCAP-v1.2.0-Windows-Setup
Compression=lzma
SolidCompression=yes
ArchitecturesInstallIn64BitMode=x64compatible
PrivilegesRequired=lowest
SetupIconFile=..\Uncap.Desktop\Assets\uncap.ico
UninstallDisplayIcon={app}\UNCAP.exe

[Files]
Source: "..\publish\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\UNCAP"; Filename: "{app}\UNCAP.exe"
Name: "{autodesktop}\UNCAP"; Filename: "{app}\UNCAP.exe"

[Run]
Filename: "{app}\UNCAP.exe"; Description: "Launch UNCAP"; Flags: nowait postinstall skipifsilent
