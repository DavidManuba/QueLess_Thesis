' ==============================================================
'  QueueLess: start the PWD ID bot with NO terminal window.
'  Double-click once before your demo. From then on, every new PWD
'  registration in the app is checked automatically.
'  To stop it: double-click "Stop PWD bot.vbs".
' ==============================================================
Option Explicit
Dim fso, sh, here, wmi, running

Set fso = CreateObject("Scripting.FileSystemObject")
Set sh = CreateObject("WScript.Shell")
here = fso.GetParentFolderName(WScript.ScriptFullName)
sh.CurrentDirectory = here

' Already running? Don't start a second copy.
Set wmi = GetObject("winmgmts:\\.\root\cimv2")
Set running = wmi.ExecQuery("SELECT * FROM Win32_Process WHERE CommandLine LIKE '%pwd_verify_bot.py%' OR CommandLine LIKE '%bot_hidden_loop.bat%'")
If running.Count > 0 Then
    MsgBox "The QueueLess PWD bot is already running." & vbCrLf & vbCrLf & _
           "New PWD registrations are being checked automatically.", vbInformation, "QueueLess PWD bot"
    WScript.Quit
End If

' Python must be installed.
If sh.Run("cmd /c where python >nul 2>nul", 0, True) <> 0 Then
    MsgBox "Python was not found on this computer." & vbCrLf & _
           "Install Python and tick 'Add python.exe to PATH', then try again.", vbExclamation, "QueueLess PWD bot"
    WScript.Quit
End If

If Not fso.FileExists(here & "\serviceAccountKey.json") Then
    MsgBox "serviceAccountKey.json is missing from:" & vbCrLf & here, vbExclamation, "QueueLess PWD bot"
    WScript.Quit
End If

' Start the bot loop hidden (0 = no window), don't wait for it.
sh.Run "cmd /c """ & here & "\bot_hidden_loop.bat""", 0, False

MsgBox "QueueLess PWD bot started." & vbCrLf & vbCrLf & _
       "Chrome will open the DOH verification page in a few seconds." & vbCrLf & _
       "If it shows 'Verify you are human', click it once, then minimize Chrome (don't close it)." & vbCrLf & vbCrLf & _
       "New PWD registrations are now checked automatically." & vbCrLf & _
       "Log: bot_log.txt in this folder.", vbInformation, "QueueLess PWD bot"
