$ErrorActionPreference = 'Stop'

try {
    Add-Type -AssemblyName System.Runtime.WindowsRuntime

    $null = [Windows.UI.Input.Inking.InkStrokeBuilder, Windows.UI.Input.Inking, ContentType = WindowsRuntime]
    $null = [Windows.UI.Input.Inking.InkStrokeContainer, Windows.UI.Input.Inking, ContentType = WindowsRuntime]
    $null = [Windows.UI.Input.Inking.InkRecognizerContainer, Windows.UI.Input.Inking, ContentType = WindowsRuntime]
    $null = [Windows.UI.Input.Inking.InkRecognitionResult, Windows.UI.Input.Inking, ContentType = WindowsRuntime]
    $null = [Windows.UI.Input.Inking.InkRecognitionTarget, Windows.UI.Input.Inking, ContentType = WindowsRuntime]

    $asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
        $_.Name -eq 'AsTask' -and
        $_.GetParameters().Count -eq 1 -and
        $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
    })[0]
    if ($null -eq $asTaskGeneric) {
        throw 'Windows handwriting runtime is unavailable'
    }

    function Await($operation, $resultType) {
        $asTask = $asTaskGeneric.MakeGenericMethod($resultType)
        $task = $asTask.Invoke($null, @($operation))
        $task.Wait(-1) | Out-Null
        return $task.Result
    }

    $strokeBuilder = New-Object Windows.UI.Input.Inking.InkStrokeBuilder
    $strokeContainer = New-Object Windows.UI.Input.Inking.InkStrokeContainer

    foreach ($line in [System.IO.File]::ReadAllLines($env:INK_INPUT_FILE, [System.Text.Encoding]::UTF8)) {
        if ([string]::IsNullOrWhiteSpace($line)) {
            continue
        }
        $points = New-Object 'System.Collections.Generic.List[Windows.Foundation.Point]'
        foreach ($pair in $line.Trim().Split(' ')) {
            $xy = $pair.Split(',')
            if ($xy.Length -ne 2) {
                continue
            }
            $points.Add((New-Object Windows.Foundation.Point([double]$xy[0], [double]$xy[1])))
        }
        if ($points.Count -eq 0) {
            continue
        }
        if ($points.Count -eq 1) {
            $p = $points[0]
            $points.Add((New-Object Windows.Foundation.Point(($p.X + 1.0), $p.Y)))
        }
        $strokeContainer.AddStroke($strokeBuilder.CreateStroke($points))
    }

    $recognizerContainer = New-Object Windows.UI.Input.Inking.InkRecognizerContainer
    if ($recognizerContainer.GetRecognizers().Count -eq 0) {
        throw 'No system handwriting recognizer is installed'
    }

    $resultType = [System.Collections.Generic.IReadOnlyList[Windows.UI.Input.Inking.InkRecognitionResult]]
    $results = Await ($recognizerContainer.RecognizeAsync($strokeContainer, [Windows.UI.Input.Inking.InkRecognitionTarget]::All)) $resultType

    $parts = New-Object System.Collections.Generic.List[string]
    foreach ($result in $results) {
        $top = $result.GetTextCandidates() | Select-Object -First 1
        if ($null -ne $top -and -not [string]::IsNullOrEmpty([string]$top)) {
            $parts.Add([string]$top)
        }
    }

    [System.IO.File]::WriteAllText($env:INK_OUTPUT_FILE, ($parts -join ''), (New-Object System.Text.UTF8Encoding($false)))
} catch {
    [System.IO.File]::WriteAllText($env:INK_OUTPUT_FILE, $_.Exception.Message, (New-Object System.Text.UTF8Encoding($false)))
    exit 1
}