$ErrorActionPreference = "Stop"

$ProjectDir = $PSScriptRoot
$JdkBin = "C:\Program Files\Java\jdk-17.0.1\bin"
$Javac = Join-Path $JdkBin "javac.exe"
$JarTool = Join-Path $JdkBin "jar.exe"

$McRoot = "D:\mc\PCL全版本\.minecraft"
$McInstance = Join-Path $McRoot "versions\1.20.4-Fabric_0.17.2 拍摄建筑服务器"
$McIntermediary = Join-Path $McInstance ".fabric\remappedJars\minecraft-1.20.4-0.17.2\client-intermediary.jar"
$ProcessedMods = Join-Path $McInstance ".fabric\processedMods"
$ModsDir = Join-Path $McInstance "mods"
$LibRoot = Join-Path $McRoot "libraries"
$FabricApiJars = Get-ChildItem -Path $ProcessedMods -Filter "fabric-*.jar" | Select-Object -ExpandProperty FullName
$ShellJar = Join-Path $ProjectDir "build\libs\mc-cn-hub-shell.jar"

if (-not (Test-Path -LiteralPath $ShellJar)) {
    throw "Missing shell JAR at $ShellJar. Run build-shell.ps1 first."
}

$CompileJars = @(
    $ShellJar,
    $McIntermediary,
    (Join-Path $LibRoot "net\fabricmc\fabric-loader\0.17.2\fabric-loader-0.17.2.jar"),
    (Join-Path $LibRoot "org\joml\joml\1.10.5\joml-1.10.5.jar"),
    (Join-Path $LibRoot "com\google\code\gson\gson\2.10.1\gson-2.10.1.jar"),
    (Join-Path $LibRoot "org\slf4j\slf4j-api\2.0.7\slf4j-api-2.0.7.jar"),
    (Join-Path $LibRoot "com\google\guava\guava\32.1.2-jre\guava-32.1.2-jre.jar"),
    (Join-Path $LibRoot "com\mojang\brigadier\1.2.9\brigadier-1.2.9.jar"),
    (Join-Path $LibRoot "it\unimi\dsi\fastutil\8.5.12\fastutil-8.5.12.jar"),
    (Join-Path $LibRoot "org\lwjgl\lwjgl-glfw\3.3.2\lwjgl-glfw-3.3.2.jar"),
    (Join-Path $LibRoot "io\netty\netty-buffer\4.1.97.Final\netty-buffer-4.1.97.Final.jar")
) + $FabricApiJars

$HotClasses = Join-Path $ProjectDir "build\hot-classes"
$LibsOut = Join-Path $ProjectDir "build\libs"
if (Test-Path -LiteralPath $HotClasses) { Remove-Item -LiteralPath $HotClasses -Recurse -Force }
New-Item -ItemType Directory -Path $HotClasses -Force | Out-Null
New-Item -ItemType Directory -Path $LibsOut -Force | Out-Null

$Classpath = $CompileJars -join ";"
$Sources = Get-ChildItem -Path (Join-Path $ProjectDir "src\hot\java") -Recurse -Filter "*.java" |
    Select-Object -ExpandProperty FullName

Write-Host "[mc-cn-hub] Compiling $($Sources.Count) hot Java files..."
& $Javac --release 17 -encoding UTF-8 -proc:none -Xlint:unchecked -cp $Classpath -d $HotClasses $Sources
if ($LASTEXITCODE -ne 0) {
    throw "Hot compilation failed with exit code $LASTEXITCODE"
}

$OutHotJar = Join-Path $LibsOut "mc-cn-hub-hot.jar"
& $JarTool cf $OutHotJar -C $HotClasses .
if ($LASTEXITCODE -ne 0) {
    throw "Hot JAR packaging failed"
}

$ConfigDir = Join-Path $McInstance "config\cn-hub"
New-Item -ItemType Directory -Path $ConfigDir -Force | Out-Null
Copy-Item -LiteralPath $OutHotJar -Destination (Join-Path $ConfigDir "hot.jar") -Force
Write-Host "[mc-cn-hub] Hot JAR ready: $OutHotJar"
