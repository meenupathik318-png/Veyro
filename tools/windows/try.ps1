# Runs the installer the way a person would: waits for each question and then answers it. "marker=>answer"
param([string]$Bat, [string[]]$Answers, [int]$Seconds = 240)
$i = New-Object System.Diagnostics.ProcessStartInfo "cmd.exe", "/c `"$Bat`""
$i.UseShellExecute = $false; $i.RedirectStandardInput = $true; $i.RedirectStandardOutput = $true; $i.RedirectStandardError = $true
$i.WorkingDirectory = Split-Path $Bat
$p = [System.Diagnostics.Process]::Start($i)
$text = New-Object System.Text.StringBuilder
$buf = New-Object char[] 4096
$read = $p.StandardOutput.ReadAsync($buf, 0, 4096)
$err = $p.StandardError.ReadToEndAsync()
$end = (Get-Date).AddSeconds($Seconds); $from = 0; $k = 0
while ((Get-Date) -lt $end) {
  if ($read.IsCompleted) { $n = $read.Result; if ($n -eq 0) { break }; [void]$text.Append($buf, 0, $n); $read = $p.StandardOutput.ReadAsync($buf, 0, 4096); continue }
  if ($k -lt $Answers.Count) {
    $m, $a = $Answers[$k] -split '=>', 2
    $at = $text.ToString().IndexOf($m, $from)
    if ($at -ge 0) { Start-Sleep -Milliseconds 400; $from = $at + $m.Length; try { $p.StandardInput.Write($(if ($a.Length -gt 1) { $a + "`r`n" } else { $a })); $p.StandardInput.Flush() } catch { }; $k++ }
  }
  Start-Sleep -Milliseconds 60
}
if (-not $p.HasExited) { $p.WaitForExit(3000) | Out-Null }
if (-not $p.HasExited) { [void]$text.Append("`n(STILL RUNNING, stopped)"); $p.Kill() }
$all = $text.ToString() + "`n" + $(if ($err.IsCompleted) { $err.Result } else { "" })
Write-Host $all
Write-Host "exit code $($p.ExitCode), answered $k of $($Answers.Count)"
$global:Said = $all; $global:Code = $p.ExitCode; $global:Answered = $k
