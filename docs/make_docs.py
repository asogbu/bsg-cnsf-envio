#!/usr/bin/env python3
"""Generates docs/user-guide-mac.pdf and docs/user-guide-windows.pdf (Spanish, for end users).

Uses headless Google Chrome to print HTML to PDF. The PDFs are committed, so Chrome is only
needed when the guide text changes. Run: python3 docs/make_docs.py
"""
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
VERSION = (HERE.parent / "VERSION").read_text().strip()
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

CSS = """
@page { size: Letter; margin: 11mm 15mm; }
* { box-sizing: border-box; }
body { font-family: -apple-system, 'Helvetica Neue', Arial, sans-serif; color: #1f2933; font-size: 10.2pt; line-height: 1.34; margin: 0; }
h1 { font-size: 22pt; margin: 0; color: #941E16; }
.hd { display: flex; align-items: center; gap: 18px; border-bottom: 3px solid #941E16; padding-bottom: 8px; margin-bottom: 10px; }
.hd img { height: 52px; }
.hd .sub { margin: 2px 0 0; }
.sub { color: #52606d; margin: 2px 0 14px; font-size: 12pt; }
h2 { font-size: 14pt; color: #941E16; border-bottom: 2px solid #e6dcda; padding-bottom: 3px; margin: 11px 0 5px; break-after: avoid; }
.box { background: #fbf1f0; border-left: 5px solid #941E16; padding: 8px 12px; border-radius: 4px; margin: 8px 0; }
.warn { background: #fff6e5; border-left-color: #e08e0b; }
.ok { background: #eaf7ee; border-left-color: #2f9e57; }
ol.steps { list-style: none; padding: 0; margin: 6px 0; counter-reset: n; }
ol.steps > li { counter-increment: n; position: relative; padding: 4px 0 4px 38px; margin: 4px 0; min-height: 28px; }
ol.steps > li::before { content: counter(n); position: absolute; left: 0; top: 3px; width: 26px; height: 26px; border-radius: 13px; background: #941E16; color: #fff; font-weight: 700; text-align: center; line-height: 26px; }
ul { margin: 4px 0; padding-left: 20px; }
li { margin: 2px 0; }
table { border-collapse: collapse; width: 100%; font-size: 10pt; }
td, th { border: 1px solid #e6dcda; padding: 3px 8px; vertical-align: top; text-align: left; }
th { background: #f5f1f0; }
code, .f { font-family: Menlo, Consolas, monospace; background: #f5f1f0; padding: 0 4px; border-radius: 3px; font-size: 10pt; }
.foot { margin-top: 10px; font-size: 9pt; color: #52606d; border-top: 1px solid #e6dcda; padding-top: 6px; }
.box, li, tr { break-inside: avoid; }
"""

FIRST_RUN = {
    "Mac": """
<ol class="steps">
<li>Descomprime el archivo <span class="f">EnvioCNSF-Mac.zip</span> y arrastra <b>EnvioCNSF</b> (el icono de la aplicación) a la carpeta <b>Aplicaciones</b>.</li>
<li>Ábrelo con <b>clic derecho → Abrir → Abrir</b>.</li>
</ol>
<div class="box warn"><b>¿Solo aparece “Cancelar”?</b> Es normal en Mac recientes. Ve a <b>Ajustes del Sistema → Privacidad y seguridad</b>,
baja hasta el aviso de EnvioCNSF y pulsa <b>“Abrir de todos modos”</b>. Esto se hace <b>una sola vez</b>; después abre con doble clic.
El aviso aparece porque el programa es interno y no está firmado con un certificado comercial.</div>
""",
    "Windows": """
<ol class="steps">
<li>Haz <b>clic derecho</b> sobre <span class="f">EnvioCNSF-Windows.zip</span> → <b>Extraer todo…</b> → <b>Extraer</b>. (No lo abras desde dentro del zip.)</li>
<li>Abre la carpeta <b>EnvioCNSF</b> y haz doble clic en <span class="f">Iniciar-EnvioCNSF.bat</span>.</li>
</ol>
<div class="box warn"><b>¿Aparece una advertencia de seguridad?</b> Es normal la primera vez. Windows muestra
<b>“Abrir archivo - Advertencia de seguridad”</b> (en inglés, <i>Open File - Security Warning</i>) y dice que no se pudo
comprobar el editor, porque el programa es interno y no está firmado con un certificado comercial.
Pulsa <b>“Ejecutar”</b> (<i>Run</i>). Si no quieres que vuelva a preguntar, desmarca
<b>“Preguntar siempre antes de abrir este archivo”</b> antes de pulsar Ejecutar.<br>
Si en tu equipo ves en cambio <b>“Windows protegió su PC”</b>, pulsa <b>“Más información”</b> y luego
<b>“Ejecutar de todas formas”</b>.</div>
""",
}


def html(so: str) -> str:
    return f"""<!doctype html><html lang="es"><head><meta charset="utf-8"><title>Envío CNSF - Guía</title><style>{CSS}</style></head><body>

<div class="hd"><img src="../assets/logo.png"><div><h1>Envío CNSF</h1>
<div class="sub">Archivo cifrado para el SEIVE en tres pasos · Guía para {so}</div></div></div>

<div class="box"><b>¿Qué hace este programa?</b><br>
Toma el PDF del anexo (A32.10.6 o A32.11.1) y entrega el archivo que pide la CNSF: con el nombre correcto, comprimido y cifrado.
Antes eran varios pasos a mano; ahora es arrastrar el PDF y dar un clic.
No necesitas instalar Java ni ningún otro programa.</div>

<h2>Antes de empezar, ten a la mano</h2>
<ul>
<li><b>El PDF del anexo</b>, ya llenado y con la firma autógrafa.</li>
<li><b>La llave privada de la empresa</b>, un archivo que termina en <span class="f">.asc</span> (por ejemplo <span class="f">PrivBAS121220IW1.asc</span>). Te la pedirá el programa la primera vez.
Si no la tienes, se descarga en el SEIVE: <b>Perfil → Llave</b>.</li>
<li><b>Usuario y contraseña del SEIVE.</b> El usuario es el RFC de la empresa (<b>BAS121220IW1</b>). La contraseña te la da Bienseguro.</li>
<li><b>Acceso al correo</b> <b>contacto@bienseguro.net</b>. Ahí llega el código de verificación del SEIVE y las respuestas de la CNSF.</li>
</ul>

<h2>1 · Abrir el programa por primera vez</h2>
{FIRST_RUN[so]}

<h2>2 · Cada vez que haya que enviar un anexo</h2>
<ol class="steps">
<li><b>Arrastra el PDF</b> a la ventana (o haz clic en el recuadro y elígelo).</li>
<li><b>Revisa los datos</b> que aparecen: <i>Trámite</i>, <i>RFC</i> y <i>Fecha del aviso</i> (la fecha del aviso a la CNSF, por ejemplo <span class="f">22/12/2026</span>;
haz clic en el botón del calendario y elige el día, o pulsa «Hoy», o escríbela como 22/12/2026). Si el PDF ya se llama <span class="f">A32_10_6POLIZ…</span> o <span class="f">A32_11_1AVISO…</span>, se llenan solos.
La primera vez, el programa te pedirá la <b>llave privada</b>: selecciónala y listo, no vuelve a preguntar.</li>
<li>Pulsa <b>“Generar archivo cifrado”</b>.</li>
</ol>
<div class="box ok"><b>Resultado:</b> junto a tu PDF aparece un archivo que termina en <span class="f">.zip.pgp</span>
(por ejemplo <span class="f">A32_10_6BAS121220IW120261222.zip.pgp</span>). <b>Ese es el que se sube al SEIVE.</b></div>

<h2>3 · Subirlo al SEIVE</h2>
<p>Entra a <b>https://seive.cnsf.gob.mx/Account/Login</b> (el programa tiene un botón <i>“Abrir SEIVE”</i> que lo abre por ti).</p>
<ol class="steps">
<li>Inicia sesión con el usuario y la contraseña. Si pide un <b>código de verificación</b>, llega al correo <b>contacto@bienseguro.net</b>.</li>
<li>Entra a <b>Publicaciones → Crear Publicación</b> y elige el anexo (A32.10.6 o A32.11.1).</li>
<li>En <b>Fecha de corte</b> pon la misma fecha del nombre del archivo (no puede ser posterior al día del envío) y pulsa <b>Asignar</b>.</li>
<li>Comprueba que el <b>nombre del archivo que espera el SEIVE</b> sea el mismo que generó el programa.</li>
<li>Pulsa <b>Seleccionar archivo → Abrir → Cerrar → Enviar a CNSF</b>. Guarda el <b>acuse de envío</b>.</li>
</ol>

<h2>4 · Después del envío</h2>
<p>Llegan dos correos a <b>contacto@bienseguro.net</b>:</p>
<ul>
<li><b>Confirmación de recepción:</b> la CNSF recibió el archivo.</li>
<li><b>Resultado de validación</b>, con un archivo adjunto:
  <ul>
  <li><span class="f">.zip.apr</span> = <b>aprobado</b>. Dentro está el acuse de entrega exitosa.</li>
  <li><span class="f">.zip.rec</span> = <b>rechazado</b>. Dentro vienen las causas; corrígelas y vuelve a enviar.</li>
  </ul>
  Para abrir cualquiera de los dos, <b>quítale la última extensión</b> (<span class="f">.apr</span> o <span class="f">.rec</span>) al nombre del archivo, para que quede <span class="f">.zip</span>.</li>
</ul>

<h2>Si algo no sale</h2>
<table>
<tr><th style="width:36%">Qué ves</th><th>Qué hacer</th></tr>
<tr><td>“El RFC debe tener 12 caracteres”</td><td>Revisa que el RFC esté completo y sin espacios.</td></tr>
<tr><td>“Ya existe… ¿Deseas reemplazarlo?”</td><td>Ya generaste ese archivo antes. Elige <b>Sí</b> si es el mismo envío.</td></tr>
<tr><td>“Ese archivo no es una llave PRIVADA”</td><td>Seleccionaste la llave equivocada (quizá la pública). Usa la privada de la empresa.</td></tr>
<tr><td>El SEIVE dice que el nombre del archivo es incorrecto</td><td>Revisa que la <b>fecha de corte</b> del SEIVE sea la misma que la del nombre del archivo.</td></tr>
<tr><td>Llegó un <span class="f">.zip.rec</span></td><td>Quita <span class="f">.rec</span> al nombre, ábrelo, lee las causas, corrige el PDF y genera el archivo de nuevo.</td></tr>
<tr><td>Un mensaje de error con el botón <b>“Mostrar registro”</b></td><td>Pulsa el botón: se muestra un archivo <span class="f">error.log</span>. Mándalo a soporte (abajo) junto con una captura de pantalla.</td></tr>
</table>

<h2>Seguridad</h2>
<ul>
<li>La <b>llave privada es confidencial</b>: no la mandes por correo ni por chat abierto. Con ella se puede firmar a nombre de la empresa.</li>
<li>El programa la guarda solo en esta computadora. Si dejas de usarlo, borra la llave con el menú <b>Llave → Borrar llave privada de esta computadora…</b></li>
<li>Al abrirse, el programa consulta en GitHub si hay una versión nueva. Solo lee el número de versión; no envía tus archivos ni tus datos. Si hay una, te lo avisa y puedes descargarla. Si no hay internet, no pasa nada.</li>
<li>Para desinstalar el programa, basta borrar su carpeta.</li>
<li>El programa <b>no revisa el contenido</b> del PDF. Antes de subirlo, confirma que es el documento correcto.</li>
</ul>

<div class="foot"><b>Herramienta interna de uso exclusivo autorizado por Bienseguro, Agente de Seguros y de Fianzas, S.A. de C.V.</b>
No es una herramienta oficial de la CNSF ni está afiliada a ella. Usa componentes de la herramienta PGP de la CNSF y la librería BouncyCastle.<br>
<b>Dudas, errores o sugerencias:</b> Santiago Orozco · santiago.orozco@bienseguro.net · Versión {VERSION}</div>
</body></html>"""


def main() -> int:
    for so in ("Mac", "Windows"):
        h = HERE / f"_guide-{so.lower()}.html"
        pdf = HERE / f"user-guide-{so.lower()}.pdf"
        h.write_text(html(so), encoding="utf-8")
        r = subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--no-pdf-header-footer",
                            f"--print-to-pdf={pdf}", h.as_uri()], capture_output=True, text=True)
        if not pdf.is_file():
            sys.exit(f"No se generó {pdf}:\n{r.stderr}")
        h.unlink()
        print(pdf)
    return 0


if __name__ == "__main__":
    sys.exit(main())
