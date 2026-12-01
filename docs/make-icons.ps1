Add-Type -AssemblyName System.Drawing
foreach ($size in @(192,512)) {
  $bitmap = New-Object System.Drawing.Bitmap($size,$size)
  $g = [System.Drawing.Graphics]::FromImage($bitmap)
  $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
  $g.Clear([System.Drawing.Color]::FromArgb(17,17,17))
  $white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(245,245,245))
  $red = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255,68,76))
  $s = $size / 192.0
  $g.FillRectangle($white,[single](38*$s),[single](45*$s),[single](116*$s),[single](9*$s))
  for ($i=0;$i -lt 3;$i++) {
    $y=69+$i*25
    $g.FillEllipse($red,[single](39*$s),[single]($y*$s),[single](10*$s),[single](10*$s))
    $g.FillRectangle($white,[single](61*$s),[single](($y+1)*$s),[single]((92-$i*11)*$s),[single](8*$s))
  }
  $bitmap.Save((Join-Path $PSScriptRoot "icon-$size.png"),[System.Drawing.Imaging.ImageFormat]::Png)
  $red.Dispose(); $white.Dispose(); $g.Dispose(); $bitmap.Dispose()
}