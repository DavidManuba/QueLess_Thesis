' ==============================================================
'  QueueLess: stop the PWD ID bot started by "Start PWD bot.vbs".
' ==============================================================
Option Explicit
Dim wmi, procs, p, n
Set wmi = GetObject("winmgmts:\\.\root\cimv2")
n = 0
' 1) the restart loop first, so it doesn't start the bot again
Set procs = wmi.ExecQuery("SELECT * FROM Win32_Process WHERE CommandLine LIKE '%bot_hidden_loop.bat%'")
For Each p In procs
    p.Terminate
    n = n + 1
Next
' 2) the bot itself, then the Chrome window it opened (Playwright)
Set procs = wmi.ExecQuery("SELECT * FROM Win32_Process WHERE CommandLine LIKE '%pwd_verify_bot.py%' OR ((Name = 'chrome.exe' OR Name = 'node.exe') AND CommandLine LIKE '%playwright%')")
For Each p In procs
    On Error Resume Next
    p.Terminate
    On Error GoTo 0
    n = n + 1
Next
If n = 0 Then
    MsgBox "The QueueLess PWD bot was not running.", vbInformation, "QueueLess PWD bot"
Else
    MsgBox "QueueLess PWD bot stopped." & vbCrLf & _
           "The dashboard will show the bot as offline within 3 minutes.", vbInformation, "QueueLess PWD bot"
End If
