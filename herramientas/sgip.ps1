# SGIP: lanzador del paquete de entrega (Windows 10 y 11, PowerShell 5.1, sin Git Bash).
#
# Lo llaman INICIAR-SGIP.cmd y DETENER-SGIP.cmd (o las tareas de VS Code):
#     powershell -ExecutionPolicy Bypass -File herramientas\sgip.ps1 iniciar | detener
#
# Enciende tres procesos, uno por capa del sistema, siempre en los mismos puertos:
#     base de datos  mysqld (el MySQL instalado, con una carpeta de datos PROPIA)  127.0.0.1:3307
#     back           java -jar entrega\backend\sgip.jar (con el Java del paquete) 127.0.0.1:8080
#     front          node web\servidor-entrega.mjs (sirve web\dist y reenvía /api) 127.0.0.1:5173
#
# Nunca toca el MySQL del computador: no usa su servicio, ni su puerto 3306, ni su contraseña, ni sus
# bases. Todo lo que crea queda en la carpeta datos-sgip\ de este paquete:
#     datos-sgip\mysql\        la base de datos propia (se crea la primera vez)
#     datos-sgip\archivos\     las imágenes de los productos que se suban
#     datos-sgip\registros\    los registros (logs) de cada paso
#     datos-sgip\estado.json   los PID y puertos de lo encendido (para poder apagarlo después)
#     datos-sgip\base.cargada  marca: la tienda de ejemplo ya se cargó (no se vuelve a cargar)
#
# Variables de entorno opcionales (las usa la prueba automática):
#     SGIP_SIN_NAVEGADOR=1  no abre el navegador al terminar
#
# Este archivo va en UTF-8 con BOM y CRLF: así PowerShell 5.1 lee bien las tildes.

param(
    [Parameter(Position = 0)]
    [ValidateSet('iniciar', 'detener')]
    [string]$Orden = 'iniciar'
)

$ErrorActionPreference = 'Stop'
# Que las tildes de los mensajes salgan bien en la ventana negra.
try { [Console]::OutputEncoding = [Text.Encoding]::UTF8 } catch { }

# ---- Rutas y puertos ---------------------------------------------------------------------------------
# La raíz es la carpeta descomprimida (la que contiene herramientas\). Puede tener espacios y tildes.
$Raiz          = Split-Path -Parent $PSScriptRoot
$Datos         = Join-Path $Raiz 'datos-sgip'
$DirMysql      = Join-Path $Datos 'mysql'
$DirArchivos   = Join-Path $Datos 'archivos'
$DirRegistros  = Join-Path $Datos 'registros'
$ArchivoEstado = Join-Path $Datos 'estado.json'
$MarcaCargada  = Join-Path $Datos 'base.cargada'
$Volcado       = Join-Path $Raiz 'database\entrega\sgip_entrega.sql'
$Usuarios      = Join-Path $Raiz 'database\entrega\usuarios_entrega.sql'
$Java          = Join-Path $Raiz 'entrega\java\bin\java.exe'
$Jar           = Join-Path $Raiz 'entrega\backend\sgip.jar'
$ServidorFront = Join-Path $Raiz 'web\servidor-entrega.mjs'
$Dist          = Join-Path $Raiz 'web\dist'

$PuertoBase  = 3307
$PuertoBack  = 8080
$PuertoFront = 5173
$Direccion   = "http://127.0.0.1:$PuertoFront"

# MySQL 8.0.16 es la primera versión que respeta las reglas CHECK que usa la base de SGIP.
$MysqlMinimo = [version]'8.0.16'
$NodeMinimo  = 18

# Que nada del entorno del usuario se cuele en la conexión a la base.
Remove-Item Env:MYSQL_PWD, Env:MYSQL_HOST, Env:MYSQL_TCP_PORT -ErrorAction SilentlyContinue

# PID de lo que lanza ESTA ejecución: si algo falla a mitad, se apaga solo eso.
$script:Lanzados = @{}

# ---- Mensajes ----------------------------------------------------------------------------------------
function Decir([string]$Texto) { Write-Host $Texto }
function Anunciar-Paso([string]$Texto) { Write-Host ''; Write-Host "-> $Texto" -ForegroundColor Cyan }
# Un fallo se lanza como excepción con el mensaje en español; el bloque final lo muestra y apaga lo encendido.
function Fallar([string]$Texto) { throw [System.Exception]::new($Texto) }
function Nombre-Registro([string]$Archivo) { return "datos-sgip\registros\$Archivo" }

# ---- Utilidades de procesos, puertos y HTTP ----------------------------------------------------------

# Ejecuta un programa, espera a que termine y devuelve su código de salida. La salida y los errores van
# a un archivo de registro; la entrada puede venir de un archivo (por ejemplo, el volcado de la base).
function Ejecutar-Y-Esperar([string]$Programa, [string]$Argumentos, [string]$Registro, [string]$Entrada = '') {
    $opciones = @{
        FilePath               = $Programa
        ArgumentList           = $Argumentos
        NoNewWindow            = $true
        Wait                   = $true
        PassThru               = $true
        RedirectStandardOutput = $Registro
        RedirectStandardError  = "$Registro.err"
    }
    if ($Entrada) { $opciones.RedirectStandardInput = $Entrada }
    $proceso = Start-Process @opciones
    return $proceso.ExitCode
}

# Lanza un programa oculto y desligado de esta ventana (cerrarla no lo apaga); devuelve su PID.
# Siempre con la salida a un archivo: así Windows lo crea directamente, sin preguntar nada.
function Lanzar-Oculto([string]$Programa, [string]$Argumentos, [string]$Carpeta, [string]$Registro) {
    $proceso = Start-Process -FilePath $Programa -ArgumentList $Argumentos -WorkingDirectory $Carpeta `
        -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $Registro -RedirectStandardError "$Registro.err"
    return $proceso.Id
}

function Proceso-Vivo($IdProceso) {
    if (-not $IdProceso) { return $false }
    return [bool](Get-Process -Id $IdProceso -ErrorAction SilentlyContinue)
}

function Linea-De-Comando($IdProceso) {
    $p = Get-CimInstance Win32_Process -Filter "ProcessId=$IdProceso" -ErrorAction SilentlyContinue
    if ($p) { return [string]$p.CommandLine }
    return ''
}

# PID del programa que escucha en un puerto (IPv4 o IPv6), o $null si el puerto está libre.
function Duenio-Del-Puerto([int]$Puerto) {
    $conexion = Get-NetTCPConnection -State Listen -LocalPort $Puerto -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($conexion) { return [int]$conexion.OwningProcess }
    return $null
}

# «node.exe (PID 1234, C:\Program Files\nodejs\node.exe)»: para decir quién ocupa un puerto.
function Describir-Proceso([int]$IdProceso) {
    $p = Get-Process -Id $IdProceso -ErrorAction SilentlyContinue
    if (-not $p) { return "PID $IdProceso" }
    $ruta = ''
    try { $ruta = $p.Path } catch { }
    if ($ruta) { return "$($p.ProcessName).exe (PID $IdProceso, $ruta)" }
    return "$($p.ProcessName).exe (PID $IdProceso)"
}

# Código HTTP de una dirección local (0 si no responde). Sin proxy: siempre va directo a 127.0.0.1.
function Codigo-Http([string]$Url) {
    try {
        $peticion = [Net.HttpWebRequest]::Create($Url)
        $peticion.Proxy = $null
        $peticion.Timeout = 5000
        $peticion.AllowAutoRedirect = $false
        $respuesta = $peticion.GetResponse()
        $codigo = [int]$respuesta.StatusCode
        $respuesta.Close()
        return $codigo
    } catch [Net.WebException] {
        $respuesta = $_.Exception.Response
        if ($respuesta) { $codigo = [int]$respuesta.StatusCode; $respuesta.Close(); return $codigo }
        return 0
    } catch {
        return 0
    }
}

# ---- Estado en disco ---------------------------------------------------------------------------------
function Leer-Estado {
    if (-not (Test-Path -LiteralPath $ArchivoEstado)) { return $null }
    try { return (Get-Content -LiteralPath $ArchivoEstado -Raw -Encoding UTF8 | ConvertFrom-Json) } catch { return $null }
}

function Guardar-Estado {
    $estado = [ordered]@{
        base  = [ordered]@{ pid = $script:Lanzados['base'];  puerto = $PuertoBase }
        back  = [ordered]@{ pid = $script:Lanzados['back'];  puerto = $PuertoBack }
        front = [ordered]@{ pid = $script:Lanzados['front']; puerto = $PuertoFront }
    }
    $texto = $estado | ConvertTo-Json -Depth 3
    [IO.File]::WriteAllText($ArchivoEstado, $texto, (New-Object Text.UTF8Encoding($false)))
}

function Pid-Del-Estado($Estado, [string]$Parte) {
    if (-not $Estado) { return $null }
    $p = $Estado.$Parte
    if ($p -and $p.pid) { return [int]$p.pid }
    return $null
}

# Un PID guardado puede ser viejo y pertenecer ya a otro programa. Solo es «nuestro» si su línea de
# comandos lleva la ruta de ESTE paquete: la carpeta de la base, el jar o el servidor del front.
function Es-Nuestro($IdProceso, [string]$Parte) {
    if (-not (Proceso-Vivo $IdProceso)) { return $false }
    $linea = Linea-De-Comando $IdProceso
    switch ($Parte) {
        'base'  { $marca = $DirMysql }
        'back'  { $marca = $Jar }
        'front' { $marca = $ServidorFront }
    }
    return $linea.IndexOf($marca, [StringComparison]::OrdinalIgnoreCase) -ge 0
}

# Encendido de verdad: los tres PID son nuestros y en cada puerto escucha un proceso nuestro. (En Windows,
# mysqld arranca un proceso vigilante y un hijo que es el que escucha: por eso se mira el dueño del puerto
# por su línea de comandos y no por el PID guardado.)
function Esta-En-Marcha($Estado) {
    foreach ($parte in @(@('base', $PuertoBase), @('back', $PuertoBack), @('front', $PuertoFront))) {
        $id = Pid-Del-Estado $Estado $parte[0]
        if (-not (Es-Nuestro $id $parte[0])) { return $false }
        $duenio = Duenio-Del-Puerto $parte[1]
        if (-not $duenio -or -not (Es-Nuestro $duenio $parte[0])) { return $false }
    }
    return $true
}

# ¿Escucha en 3307, 8080 o 5173 algún proceso de ESTE paquete (reconocido por su línea de comandos)?
function Hay-Procesos-Nuestros-En-Los-Puertos {
    foreach ($par in @(@('base', $PuertoBase), @('back', $PuertoBack), @('front', $PuertoFront))) {
        $duenio = Duenio-Del-Puerto $par[1]
        if ($duenio -and (Es-Nuestro $duenio $par[0])) { return $true }
    }
    return $false
}

# Apaga un proceso y sus hijos (el mysqld vigilante tiene un hijo que es la base de verdad).
function Apagar-Arbol([int]$IdProceso) {
    $hijos = @(Get-CimInstance Win32_Process -Filter "ParentProcessId=$IdProceso" -ErrorAction SilentlyContinue)
    Stop-Process -Id $IdProceso -Force -ErrorAction SilentlyContinue
    foreach ($hijo in $hijos) { Stop-Process -Id $hijo.ProcessId -Force -ErrorAction SilentlyContinue }
}

# ---- Herramientas del computador ---------------------------------------------------------------------

# Node: el del PATH o el de la instalación normal. Exige la versión 18 o superior.
function Buscar-Node {
    $node = $null
    $comando = Get-Command node.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($comando) { $node = $comando.Source }
    elseif (Test-Path -LiteralPath "$env:ProgramFiles\nodejs\node.exe") { $node = "$env:ProgramFiles\nodejs\node.exe" }
    if (-not $node) { Fallar 'Falta Node.js (versión 18 o superior). Instálalo desde https://nodejs.org y vuelve a abrir INICIAR-SGIP.cmd.' }
    $registro = Join-Path $DirRegistros 'version-node.log'
    Ejecutar-Y-Esperar $node '-v' $registro | Out-Null
    $texto = (Get-Content -LiteralPath $registro -Raw -ErrorAction SilentlyContinue)
    if ($texto -notmatch 'v(\d+)\.') { Fallar "No pude leer la versión de Node ($node)." }
    if ([int]$Matches[1] -lt $NodeMinimo) { Fallar "Tu Node es la versión $($texto.Trim()); SGIP necesita Node $NodeMinimo o superior." }
    return $node
}

# Lee la salida de «mysqld --version» y dice si sirve. Sirve MySQL Server 8.0.16 o superior; MariaDB (la
# que trae XAMPP) no, aunque su número (10.x) sea mayor: su SQL y su volcado no son los de MySQL 8.
#   «... Ver 9.7.2 for Win64 ... (MySQL Community Server - GPL)»     -> 9.7.2, apta
#   «... Ver 10.4.32-MariaDB for Win64 ... (mariadb.org ...)»         -> 10.4.32, MariaDB, no apta
function Clasificar-Version-MySQL([string]$Texto) {
    $resultado = [pscustomobject]@{ version = $null; mariadb = $false; apta = $false }
    if ($Texto -match 'Ver (\d+)\.(\d+)\.(\d+)') {
        $resultado.version = [version]"$($Matches[1]).$($Matches[2]).$($Matches[3])"
    }
    $resultado.mariadb = $Texto -match 'MariaDB'
    $resultado.apta = ($null -ne $resultado.version) -and (-not $resultado.mariadb) -and ($resultado.version -ge $MysqlMinimo)
    return $resultado
}

# MySQL: se usa un mysqld instalado (sin tocar su servicio). Se revisan TODAS las candidatas: las del PATH,
# las de Program Files (de la versión más nueva a la más vieja) y la de XAMPP, y se usa la primera que sea
# MySQL 8.0.16 o superior. Si no hay ninguna, el mensaje dice qué se encontró y por qué no sirve.
function Buscar-MySQL {
    $carpetas = New-Object System.Collections.Generic.List[string]
    foreach ($comando in @(Get-Command mysqld.exe -All -ErrorAction SilentlyContinue)) {
        $carpetas.Add((Split-Path -Parent $comando.Source))
    }
    foreach ($base in @($env:ProgramFiles, ${env:ProgramFiles(x86)})) {
        if (-not $base) { continue }
        Get-ChildItem -LiteralPath (Join-Path $base 'MySQL') -Directory -Filter 'MySQL Server *' -ErrorAction SilentlyContinue |
            Sort-Object { try { [version](($_.Name -replace '^MySQL Server ', '') + '.0') } catch { [version]'0.0' } } -Descending |
            ForEach-Object { $carpetas.Add((Join-Path $_.FullName 'bin')) }
    }
    $carpetas.Add('C:\xampp\mysql\bin')

    $vistas = @{}
    $descartadas = @()
    foreach ($carpeta in $carpetas) {
        if ($vistas.ContainsKey($carpeta.ToLowerInvariant())) { continue }
        $vistas[$carpeta.ToLowerInvariant()] = $true
        $mysqld = Join-Path $carpeta 'mysqld.exe'
        $mysql = Join-Path $carpeta 'mysql.exe'
        if (-not ((Test-Path -LiteralPath $mysqld) -and (Test-Path -LiteralPath $mysql))) { continue }
        $registro = Join-Path $DirRegistros 'version-mysql.log'
        Ejecutar-Y-Esperar $mysqld '--no-defaults --version' $registro | Out-Null
        $clase = Clasificar-Version-MySQL ([string](Get-Content -LiteralPath $registro -Raw -ErrorAction SilentlyContinue))
        if ($clase.apta) {
            return @{ mysqld = $mysqld; mysql = $mysql; mysqladmin = (Join-Path $carpeta 'mysqladmin.exe'); version = $clase.version }
        }
        if ($clase.mariadb) { $descartadas += "  - MariaDB $($clase.version) en $carpeta (probablemente de XAMPP)" }
        elseif ($clase.version) { $descartadas += "  - MySQL $($clase.version) en $carpeta (demasiado viejo)" }
        else { $descartadas += "  - un mysqld de versión desconocida en $carpeta" }
    }
    if ($descartadas.Count -gt 0) {
        Fallar ("Encontré estos MySQL, pero ninguno sirve:`n" + ($descartadas -join "`n") +
            "`nSGIP necesita MySQL Server $MysqlMinimo o superior (el de Oracle, https://dev.mysql.com/downloads/mysql/; MariaDB no sirve). " +
            'Instálalo (puede convivir con XAMPP) y vuelve a abrir INICIAR-SGIP.cmd.')
    }
    Fallar ("Falta MySQL Server (el programa mysqld.exe, versión $MysqlMinimo o superior). SGIP usa el MySQL instalado con su " +
        'propia carpeta de datos; no toca tus bases. Si ya está instalado en otra carpeta, añade su carpeta bin (la que tiene ' +
        'mysqld.exe) al PATH de Windows y vuelve a abrir INICIAR-SGIP.cmd.')
}

# OneDrive (y otras carpetas sincronizadas) sube y bloquea archivos mientras la base escribe: puede dañarla.
function Esta-En-OneDrive([string]$Ruta) {
    return $Ruta -match '\\OneDrive( - [^\\]+)?(\\|$)'
}

# mysqld recibe sus rutas en la página de códigos ANSI de Windows (en español, la 1252: tildes y eñes sí).
# Una ruta con caracteres fuera de esa página (por ejemplo, chinos) no la puede abrir.
function Ruta-Cabe-En-ANSI([string]$Ruta) {
    # [Text.Encoding]::Default es la página ANSI del SISTEMA, la que usa mysqld (no la del idioma del usuario).
    $pagina = [Text.Encoding]::Default.CodePage
    $codificacion = [Text.Encoding]::GetEncoding($pagina, [Text.EncoderFallback]::ExceptionFallback, [Text.DecoderFallback]::ExceptionFallback)
    try { [void]$codificacion.GetBytes($Ruta); return $true } catch { return $false }
}

# Lo que trae el paquete: si falta algo, el zip está incompleto.
function Comprobar-Paquete {
    # Un zip bajado de internet o del correo marca sus archivos como «de otro equipo»; se les quita la
    # marca al Java y al jar del paquete para que Windows no pregunte ni los bloquee al encenderlos.
    try { Get-ChildItem -LiteralPath (Join-Path $Raiz 'entrega') -Recurse -File | Unblock-File } catch { }
    foreach ($archivo in @($Java, $Jar, $ServidorFront, (Join-Path $Dist 'index.html'), $Volcado, $Usuarios)) {
        if (-not (Test-Path -LiteralPath $archivo)) {
            Fallar "Falta $archivo. Vuelve a descomprimir el zip completo (clic derecho > Extraer todo)."
        }
    }
}

# Argumentos comunes del cliente mysql contra LA BASE DE SGIP: sin leer archivos de configuración del
# computador, siempre por TCP a 127.0.0.1:3307, usuario root sin clave (solo existe en esta base propia).
function Argumentos-Cliente { return "--no-defaults --default-character-set=utf8mb4 --protocol=tcp --host=127.0.0.1 --port=$PuertoBase --user=root" }

# ---- Pasos de «iniciar» ------------------------------------------------------------------------------

# Si 3307, 8080 o 5173 los usa otro programa, se dice cuál y se para: no se elige otro puerto a escondidas.
function Comprobar-Puertos {
    $ocupados = @()
    foreach ($puerto in @($PuertoBase, $PuertoBack, $PuertoFront)) {
        $duenio = Duenio-Del-Puerto $puerto
        if ($duenio) { $ocupados += "  - el puerto $puerto lo usa $(Describir-Proceso $duenio)" }
    }
    if ($ocupados.Count -gt 0) {
        Fallar ("SGIP necesita los puertos $PuertoBase, $PuertoBack y $PuertoFront, y hay programas usándolos:`n" +
            ($ocupados -join "`n") + "`nCierra esos programas (o apágalos desde el Administrador de tareas) y vuelve a abrir INICIAR-SGIP.cmd.")
    }
}

function Iniciar-Base($Mysql) {
    $primeraVez = -not (Test-Path -LiteralPath $MarcaCargada)
    if ($primeraVez) {
        Anunciar-Paso 'Creando la base de datos propia de SGIP (solo la primera vez)...'
        # Sin la marca, cualquier resto de un intento anterior se borra y se empieza de cero.
        if (Test-Path -LiteralPath $DirMysql) { Remove-Item -LiteralPath $DirMysql -Recurse -Force }
        $codigo = Ejecutar-Y-Esperar $Mysql.mysqld "--no-defaults --initialize-insecure `"--datadir=$DirMysql`" `"--log-error=$(Join-Path $DirRegistros 'mysql-creacion.log')`"" (Join-Path $DirRegistros 'mysql-creacion-salida.log')
        if ($codigo -ne 0) { Fallar "No se pudo crear la base de datos. Mira $(Nombre-Registro 'mysql-creacion.log')." }
    }

    Anunciar-Paso "Encendiendo la base de datos (mysqld, puerto $PuertoBase)..."
    $argumentos = "--no-defaults `"--datadir=$DirMysql`" --port=$PuertoBase --bind-address=127.0.0.1 --mysqlx=OFF " +
        "`"--log-error=$(Join-Path $DirRegistros 'mysql.log')`" --character-set-server=utf8mb4 " +
        '--collation-server=utf8mb4_0900_ai_ci --innodb-buffer-pool-size=128M --skip-log-bin'
    $script:Lanzados['base'] = Lanzar-Oculto $Mysql.mysqld $argumentos $Datos (Join-Path $DirRegistros 'mysql-salida.log')
    Guardar-Estado

    # Espera a que responda (hasta 2 minutos).
    $registro = Join-Path $DirRegistros 'mysql-espera.log'
    for ($i = 0; $i -lt 120; $i++) {
        if ((Ejecutar-Y-Esperar $Mysql.mysql "$(Argumentos-Cliente) -e `"SELECT 1`"" $registro) -eq 0) { break }
        if (-not (Proceso-Vivo $script:Lanzados['base'])) { Fallar "La base de datos se cerró sola. Mira $(Nombre-Registro 'mysql.log')." }
        Start-Sleep -Seconds 1
    }
    if ($i -ge 120) { Fallar "La base de datos no respondió a tiempo. Mira $(Nombre-Registro 'mysql.log')." }

    if ($primeraVez) {
        Anunciar-Paso 'Cargando las tablas y la tienda de ejemplo (solo la primera vez, 1 o 2 minutos)...'
        $codigo = Ejecutar-Y-Esperar $Mysql.mysql (Argumentos-Cliente) (Join-Path $DirRegistros 'carga.log') $Volcado
        if ($codigo -ne 0) {
            Fallar "La carga de la base falló. Mira $(Nombre-Registro 'carga.log.err'). La próxima vez que abras INICIAR-SGIP.cmd se vuelve a crear desde cero."
        }
        # Los usuarios de ejemplo se ponen solo la primera vez, como en producción: nada se repone a
        # escondidas y una clave cambiada sigue valiendo al reiniciar. Si un administrador queda
        # bloqueado, lo desbloquea la cuenta de plataforma.
        Anunciar-Paso 'Preparando los usuarios de ejemplo (solo la primera vez)...'
        $codigo = Ejecutar-Y-Esperar $Mysql.mysql "$(Argumentos-Cliente) sgip" (Join-Path $DirRegistros 'usuarios.log') $Usuarios
        if ($codigo -ne 0) { Fallar "No se pudieron preparar los usuarios de ejemplo. Mira $(Nombre-Registro 'usuarios.log.err')." }
        # La marca va al final: si la carga se corta, el siguiente intento recrea la base.
        Set-Content -LiteralPath $MarcaCargada -Value (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') -Encoding ASCII
    }
}

function Iniciar-Back {
    Anunciar-Paso "Encendiendo el back (Java, puerto $PuertoBack); tarda unos 30 segundos..."
    New-Item -ItemType Directory -Force -Path $DirArchivos | Out-Null
    $url = "jdbc:mysql://127.0.0.1:$PuertoBase/sgip?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=America/Bogota"
    # Toda la configuración va aquí, en la línea de órdenes: el paquete no lleva application.yml ni .env.
    $env:SGIP_ARCHIVOS_RAIZ = $DirArchivos
    $argumentos = "-Djava.awt.headless=true -Dfile.encoding=UTF-8 -jar `"$Jar`" " +
        "--server.port=$PuertoBack --server.address=127.0.0.1 " +
        "`"--spring.datasource.url=$url`" --spring.datasource.username=root --spring.datasource.password= " +
        "--spring.jpa.open-in-view=false `"--sgip.archivos.raiz=$DirArchivos`""
    $script:Lanzados['back'] = Lanzar-Oculto $Java $argumentos $Datos (Join-Path $DirRegistros 'backend.log')
    Guardar-Estado

    # El back está listo cuando una ruta protegida responde 401 (no hay sesión): hasta 4 minutos.
    for ($i = 0; $i -lt 240; $i++) {
        if ((Codigo-Http "http://127.0.0.1:$PuertoBack/api/v1/productos") -eq 401) { return }
        if (-not (Proceso-Vivo $script:Lanzados['back'])) { Fallar "El back se cerró solo. Mira $(Nombre-Registro 'backend.log')." }
        Start-Sleep -Seconds 1
    }
    Fallar "El back no respondió a tiempo. Mira $(Nombre-Registro 'backend.log')."
}

function Iniciar-Front([string]$Node) {
    Anunciar-Paso "Encendiendo el front (Node, puerto $PuertoFront)..."
    $argumentos = "`"$ServidorFront`" --puerto $PuertoFront --api http://127.0.0.1:$PuertoBack"
    $script:Lanzados['front'] = Lanzar-Oculto $Node $argumentos (Join-Path $Raiz 'web') (Join-Path $DirRegistros 'front.log')
    Guardar-Estado

    # Listo cuando responden la página y un recurso de la pantalla construida (hasta 1 minuto).
    $recurso = Get-ChildItem -LiteralPath (Join-Path $Dist 'assets') -Filter '*.js' -ErrorAction SilentlyContinue | Select-Object -First 1
    for ($i = 0; $i -lt 60; $i++) {
        $pagina = Codigo-Http "$Direccion/"
        $archivo = if ($recurso) { Codigo-Http "$Direccion/assets/$($recurso.Name)" } else { 200 }
        if ($pagina -eq 200 -and $archivo -eq 200) { return }
        if (-not (Proceso-Vivo $script:Lanzados['front'])) { Fallar "El front se cerró solo. Mira $(Nombre-Registro 'front.log.err')." }
        Start-Sleep -Seconds 1
    }
    Fallar "El front no respondió a tiempo. Mira $(Nombre-Registro 'front.log.err')."
}

function Abrir-Navegador {
    if ($env:SGIP_SIN_NAVEGADOR) { return }
    try { Start-Process $Direccion } catch { Decir "Abre tú el navegador en $Direccion" }
}

function Mostrar-Resumen {
    Decir ''
    Decir 'SGIP está encendido. Son tres programas, uno por capa:'
    Decir "  base de datos  mysqld  127.0.0.1:$PuertoBase  (PID $($script:Lanzados['base']))  Workbench: usuario root, sin clave"
    Decir "  back           java    127.0.0.1:$PuertoBack  (PID $($script:Lanzados['back']))  la API: /api/v1/..."
    Decir "  front          node    127.0.0.1:$PuertoFront  (PID $($script:Lanzados['front']))  la pantalla; reenvía /api al back"
    Decir ''
    Decir "Listo: abre $Direccion"
    Decir 'Usuarios y claves: LEEME-INSTRUCTOR.md. Para apagar todo: DETENER-SGIP.cmd.'
    Decir "Tus datos se guardan en $Datos. Si descomprimes el zip otra vez en otra carpeta, esa copia empieza vacía."
    Decir 'Puedes cerrar esta ventana: SGIP sigue encendido.'
}

function Iniciar {
    Decir 'SGIP: encendiendo el sistema.'
    New-Item -ItemType Directory -Force -Path $DirRegistros | Out-Null

    # Cerrojo con nombre (uno por carpeta del paquete): si se hace doble clic dos veces seguidas, la segunda
    # ventana no enciende nada a la vez que la primera. Windows lo suelta solo al terminar esta ventana.
    $huella = [BitConverter]::ToString([Security.Cryptography.SHA1]::Create().ComputeHash(
        [Text.Encoding]::UTF8.GetBytes($Raiz.ToLowerInvariant()))).Replace('-', '').Substring(0, 16)
    $script:Cerrojo = New-Object Threading.Mutex($false, "Local\SGIP-iniciar-$huella")
    $tengoElCerrojo = $false
    try { $tengoElCerrojo = $script:Cerrojo.WaitOne(0) } catch [Threading.AbandonedMutexException] { $tengoElCerrojo = $true }
    if (-not $tengoElCerrojo) {
        Decir 'SGIP ya se está encendiendo en otra ventana; espera a que esa diga «Listo».'
        return
    }

    # 1. Herramientas del computador y archivos del paquete.
    Anunciar-Paso 'Revisando Node, MySQL y los archivos del paquete...'
    Comprobar-Paquete
    $node = Buscar-Node
    $mysql = Buscar-MySQL
    Decir "  Node: $node"
    Decir "  MySQL $($mysql.version): $($mysql.mysqld)"
    if (Esta-En-OneDrive $Raiz) {
        Write-Host ("  Aviso: SGIP está dentro de OneDrive ($Raiz). OneDrive sincroniza los archivos de la base mientras " +
            'se usan y puede dañarla. Mejor descomprime el zip en una carpeta fuera de OneDrive, por ejemplo C:\SGIP.') -ForegroundColor Yellow
    }
    if (-not (Ruta-Cabe-En-ANSI $Raiz)) {
        Write-Host ("  Aviso: la ruta $Raiz tiene caracteres que MySQL no puede usar en este Windows. Si la base no " +
            'arranca, mueve la carpeta a una ruta sencilla, por ejemplo C:\SGIP.') -ForegroundColor Yellow
    }

    # 2. ¿Ya está encendido? Entonces solo se abre el navegador.
    $estado = Leer-Estado
    if ($estado -and (Esta-En-Marcha $estado)) {
        Decir ''
        Decir 'SGIP ya está en marcha.'
        Decir "Listo: abre $Direccion"
        Abrir-Navegador
        return
    }
    # Un estado viejo, o procesos de SGIP en sus puertos sin estado.json (se borró o se perdió): se apagan
    # primero, para volver a encender limpio en vez de quejarse de que el puerto lo usa mysqld.exe.
    if ($estado -or (Hay-Procesos-Nuestros-En-Los-Puertos)) {
        Decir 'Había un encendido anterior a medias o sin su registro; lo apago primero...'
        Detener | Out-Null
    }

    # 3. Puertos libres. 4. Base. 5. Back. 6. Front.
    Comprobar-Puertos
    Iniciar-Base $mysql
    Iniciar-Back
    Iniciar-Front $node

    # 7. Estado guardado (ya lo está) y navegador.
    Mostrar-Resumen
    Abrir-Navegador
}

# ---- «detener» ---------------------------------------------------------------------------------------

# Apaga solo los PID guardados en estado.json, y solo si siguen siendo de este paquete.
function Detener {
    $estado = Leer-Estado
    $nombres = @{ front = 'el front'; back = 'el back'; base = 'la base de datos' }
    $apagar = @{}
    foreach ($parte in 'front', 'back', 'base') {
        $id = Pid-Del-Estado $estado $parte
        if (-not $id -or -not (Proceso-Vivo $id)) { continue }
        if (Es-Nuestro $id $parte) { $apagar[$parte] = $id }
        else { Decir "El registro apuntaba a $($nombres[$parte]) (PID $id), pero ese programa no es de SGIP; no lo toco." }
    }
    # Además, quien escuche en 3307, 8080 o 5173 y sea de ESTE paquete (por su línea de comandos) también se
    # apaga: así DETENER funciona aunque estado.json se haya perdido o esté viejo.
    foreach ($par in @(@('base', $PuertoBase), @('back', $PuertoBack), @('front', $PuertoFront))) {
        if ($apagar.ContainsKey($par[0])) { continue }
        $duenio = Duenio-Del-Puerto $par[1]
        if ($duenio -and (Es-Nuestro $duenio $par[0])) { $apagar[$par[0]] = $duenio }
    }
    if ($apagar.Count -eq 0) {
        Remove-Item -LiteralPath $ArchivoEstado -Force -ErrorAction SilentlyContinue
        Decir 'SGIP no estaba en marcha.'
        return $true
    }
    Decir 'Apagando SGIP...'

    foreach ($parte in 'front', 'back') {
        if ($apagar.ContainsKey($parte)) {
            Decir "  Apagando $($nombres[$parte]) (PID $($apagar[$parte]))..."
            Apagar-Arbol $apagar[$parte]
        }
    }

    if ($apagar.ContainsKey('base')) {
        # La base se apaga de forma ordenada (mysqladmin shutdown) para no dejarla a medias; solo si no
        # responde en un minuto se fuerza.
        Decir "  Apagando la base de datos de forma ordenada (mysqladmin shutdown, PID $($apagar['base']))..."
        # mysqladmin se toma de la misma carpeta que el mysqld encendido.
        try {
            $mysqladmin = Join-Path (Split-Path -Parent (Get-Process -Id $apagar['base']).Path) 'mysqladmin.exe'
            if (Test-Path -LiteralPath $mysqladmin) {
                Ejecutar-Y-Esperar $mysqladmin "$(Argumentos-Cliente) shutdown" (Join-Path $DirRegistros 'apagado-base.log') | Out-Null
            }
        } catch { }
        for ($i = 0; $i -lt 60 -and (Proceso-Vivo $apagar['base']); $i++) { Start-Sleep -Seconds 1 }
        if (Proceso-Vivo $apagar['base']) {
            Decir '  La base no se apagó sola; la cierro a la fuerza.'
            Apagar-Arbol $apagar['base']
        }
    }

    # Espera (hasta 15 s) a que los procesos terminen y suelten sus puertos. Cuenta como resto un PID
    # apagado que siga vivo o un puerto de SGIP que siga en manos de un proceso nuestro (el hijo de mysqld).
    for ($i = 0; $i -lt 30; $i++) {
        $restos = @($apagar.Values | Where-Object { Proceso-Vivo $_ })
        foreach ($parte in @(@('base', $PuertoBase), @('back', $PuertoBack), @('front', $PuertoFront))) {
            $duenio = Duenio-Del-Puerto $parte[1]
            if ($duenio -and $apagar.ContainsKey($parte[0]) -and (Es-Nuestro $duenio $parte[0])) { $restos += $duenio }
        }
        if ($restos.Count -eq 0) { break }
        Start-Sleep -Milliseconds 500
    }

    # Si algo quedó encendido, el estado se conserva para que un segundo DETENER lo pueda apagar.
    if ($restos.Count -gt 0) {
        Decir "Algo sigue encendido (PID $($restos -join ', ')); vuelve a abrir DETENER-SGIP.cmd."
        return $false
    }
    Remove-Item -LiteralPath $ArchivoEstado -Force -ErrorAction SilentlyContinue
    Decir 'Listo: todo apagado.'
    return $true
}

# ---- Programa principal ------------------------------------------------------------------------------
# Cargado con «.» (las pruebas de verificar_piezas.sh) solo define las funciones: no enciende ni apaga nada.
if ($MyInvocation.InvocationName -eq '.') { return }

try {
    if ($Orden -eq 'detener') {
        if (Detener) { exit 0 } else { exit 1 }
    }
    Iniciar
    exit 0
} catch {
    Write-Host ''
    Write-Host "No se pudo continuar: $($_.Exception.Message)" -ForegroundColor Red
    # Se apaga solo lo que encendió esta ejecución, para no dejar nada a medias.
    if ($script:Lanzados.Count -gt 0) {
        Write-Host 'Apagando lo que alcancé a encender...'
        try { Guardar-Estado; Detener | Out-Null } catch { }
    }
    Write-Host "Los registros están en $DirRegistros"
    exit 1
}
