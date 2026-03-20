Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead('C:\Users\LENOVO\Downloads\Event Ticketing Platform - System Design Presentation - v5.pptx')
foreach($entry in $zip.Entries) {
    if($entry.Name -like '*.xml' -and $entry.FullName -like 'ppt/slides/slide*') {
        $stream = $entry.Open()
        $reader = New-Object System.IO.StreamReader($stream)
        $content = $reader.ReadToEnd()
        $reader.Close()
        $stream.Close()
        $xml = [xml]$content
        $texts = $xml.GetElementsByTagName('a:t')
        Write-Host "=== $($entry.FullName) ==="
        foreach($t in $texts) {
            Write-Host $t.InnerText
        }
        Write-Host ""
    }
}
$zip.Dispose()
