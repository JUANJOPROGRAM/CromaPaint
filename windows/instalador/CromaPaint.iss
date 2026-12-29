; Instalador de CromaPaint para Windows. Lo compila crear-instalador.ps1.
#ifndef Version
#define Version "1.3.0"
#endif
[Setup]
AppId={{6C1B0B52-6E0B-4B63-9E0C-3E0B7C2D51A7}
AppName=CromaPaint
AppVersion={#Version}
AppPublisher=JUANJOPROGRAM
DefaultDirName={autopf}\CromaPaint
DisableProgramGroupPage=yes
DisableDirPage=auto
; Se instala solo para el usuario: no pide permisos de administrador.
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\salida
OutputBaseFilename=CromaPaint-Windows-{#Version}
SetupIconFile=..\src\CromaPaint.ico
UninstallDisplayIcon={app}\CromaPaint.exe
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes
[Languages]
Name: "es"; MessagesFile: "compiler:Languages\Spanish.isl"
[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"
[InstallDelete]
Type: filesandordirs; Name: "{app}\wwwroot"
[Files]
Source: "..\publicado\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs
[Icons]
Name: "{autoprograms}\CromaPaint"; Filename: "{app}\CromaPaint.exe"
Name: "{autodesktop}\CromaPaint"; Filename: "{app}\CromaPaint.exe"; Tasks: desktopicon
[Run]
Filename: "{app}\CromaPaint.exe"; Description: "{cm:LaunchProgram,CromaPaint}"; Flags: nowait postinstall skipifsilent
; Al actualizar desde la propia app, se vuelve a abrir sola.
Filename: "{app}\CromaPaint.exe"; Flags: nowait; Check: FromApp
[Code]
function FromApp: Boolean;
begin
  Result := WizardSilent and (ExpandConstant('{param:ABRIR|0}') = '1');
end;
