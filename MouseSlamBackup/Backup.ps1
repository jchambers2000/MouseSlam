param([ValidateSet('Estimate','Offline','Snapshot','Schedule','RemoveSchedule')][string]$Mode='Estimate')
$ErrorActionPreference='Stop'
$folder='C:\ExampleSMP\Backups'
$source='C:\ExampleSMP\Server'
$name='ExampleSMP-Backup-v1'
$engine=Join-Path $PSScriptRoot 'MouseBackup.java'
$javaExe=(Get-Command java.exe -CommandType Application | Select-Object -First 1).Source
if ($Mode -eq 'RemoveSchedule') {
 Unregister-ScheduledTask -TaskName $name -Confirm
 return
}
if ($Mode -eq 'Schedule') {
 if ($PSScriptRoot -ne 'C:\Program Files\MouseSlamBackup') { throw 'Use C:\Program Files\MouseSlamBackup for scheduled jobs.' }
 if (Get-ScheduledTask -TaskName $name -ErrorAction SilentlyContinue) { throw 'Schedule already exists.' }
 $identity=[Security.Principal.WindowsIdentity]::GetCurrent().Name
 $who=New-ScheduledTaskPrincipal -UserId $identity -LogonType Interactive -RunLevel Highest
 $when=New-ScheduledTaskTrigger -Once -At (Get-Date).AddHours(6) -RepetitionInterval (New-TimeSpan -Hours 6)
 $act=New-ScheduledTaskAction -Execute "$PSHOME\powershell.exe" -Argument ('-NoProfile -NonInteractive -ExecutionPolicy RemoteSigned -File "'+$PSCommandPath+'" -Mode Snapshot') -WorkingDirectory $PSScriptRoot
 $settings=New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Hours 5)
 Register-ScheduledTask -TaskName $name -Action $act -Principal $who -Trigger $when -Settings $settings
 return
}
if ($Mode -eq 'Estimate') {
 & $javaExe $engine estimate $source $folder
 if ($LASTEXITCODE -ne 0) {throw 'Estimate failed. Check Java and paths.'}
 return
}
New-Item -ItemType Directory -Force -Path $folder | Out-Null
$log=Join-Path $folder 'backup.log'
function Write-MouseSlamLog([string]$Message) {
 $line="$(Get-Date -Format s) $Message"
 Add-Content -LiteralPath $log -Value $line
 Write-Host $line
}
$link=Join-Path $PSScriptRoot ('mount-'+[guid]::NewGuid().ToString('N'))
$shadow=$null
$linked=$false
try {
 Write-MouseSlamLog "Starting $Mode"
 if ($Mode -eq 'Snapshot') {
  if ((Get-PSDrive C).Free -lt 26GB) {throw 'Too little free space for snapshot.'}
  $created=([wmiclass]'root\cimv2:Win32_ShadowCopy').Create('C:\','ClientAccessible')
  if ($created.ReturnValue -ne 0) {throw "Snapshot failed, VSS code $($created.ReturnValue)"}
  $id=$created.ShadowID
  Write-MouseSlamLog "Temporary VSS ID $id"
  $shadow=Get-WmiObject -Class Win32_ShadowCopy -Filter "ID='$id'"
  if (!$shadow) {throw "Check VSS snapshot $id manually"}
  $target=$shadow.DeviceObject+'\'
  & "$env:SystemRoot\System32\cmd.exe" /d /c ('mklink /d "'+$link+'" "'+$target+'"')
  if ($LASTEXITCODE -ne 0) {throw 'VSS link failed'}
  $linked=$true
  $source=Join-Path $link 'ExampleSMP\Server'
 }
 & $javaExe $engine ($Mode.ToLowerInvariant()) $source $folder | ForEach-Object {Write-MouseSlamLog "$_"}
 if ($LASTEXITCODE -ne 0) {throw "Archive failed, Java exit $LASTEXITCODE"}
} catch {
 Write-MouseSlamLog "FAILED $_"
 throw
} finally {
 try {
  if ($linked) {
   & "$env:SystemRoot\System32\cmd.exe" /d /c ('rmdir "'+$link+'"')
   if ($LASTEXITCODE -ne 0) {throw "Inspect leftover link $link"}
  }
 } finally {if ($shadow) {$shadow.Delete()}}
}
Write-MouseSlamLog 'Completed'
