# OPUS · Actualizaciones, firma y publicación oficial

## Identidad y transición de instalaciones existentes

Los APK oficiales FOSS se preparan con `app.opus.music`. Gradle selecciona esa
identidad con `-PopusOfficialBuild=true`. Las compilaciones habituales conservan
`com.mochyy.mochymusic` y los sufijos de desarrollo existentes. La comprobación
Android usa `app.opus.music.updatertest`, con aptitud para instalarse junto con
ambas líneas. El namespace Kotlin queda en su ubicación histórica.

Android mantiene los datos privados separados por paquete y verifica la firma
para reemplazar una instalación. Los APK OPUS Debug disponibles en la
investigación usaban dos certificados distintos para el mismo identificador.
Eso no permite usar uno como actualización del otro. Si alguien tiene un APK
OPUS previo, identificar su paquete, código y certificado con:

```bash
aapt dump badging ruta/al/opus-anterior.apk
apksigner verify --print-certs ruta/al/opus-anterior.apk
```

Para pasar del paquete anterior a la línea oficial, conservar la app anterior
instalada. En **Ajustes → Almacenamiento → Exportar datos de usuario**, crear el
ZIP de transferencia y guardarlo fuera del almacenamiento privado de la app.
Instalar la app oficial aparte y en su pantalla de Almacenamiento elegir
**Importar datos de usuario**. Hacer la importación sobre una instalación
nueva, porque reemplaza la biblioteca de destino. Revisar biblioteca, playlists,
ajustes y descargas antes de considerar retirar la anterior.

El ZIP de transferencia usa instantáneas de la base de datos, ajustes y archivos
portables. El importador adapta las rutas heredadas del paquete de origen.
Algunas credenciales se excluyen deliberadamente y los permisos de Android
requieren nueva autorización por paquete. La copia básica de Ajustes y base de
datos es una alternativa para versiones que carezcan de transferencia completa.
El dueño debe validar los datos importantes con una instalación representativa
antes de anunciar el cambio de identidad.

La primera instalación de `app.opus.music` se ofrece manualmente desde
[Releases de OPUS](https://github.com/josiasromero030-a11y/OPUS/releases). Las
versiones sucesivas podrán actualizar esa misma instalación con la clave
aprobada y un código superior.

## Versiones y canales

Usar `opus-v1.0.0` para `versionName=1.0.0` estable y
`opus-v1.1.0-beta.1` para `versionName=1.1.0-beta.1` de Beta. El canal
Estable es el predeterminado. Beta es optativo y admite estables compatibles.
Quien cambia de Beta a Estable mantiene el APK instalado hasta que exista una
estable de código superior. Desarrollo usa SemVer con `-dev.N` y artefactos de
QA aislados. La app de pruebas obtiene esos artefactos del equipo de QA
manualmente.

Reservar un `versionCode` Android creciente para cada versión oficial,
compartido por ARM64 y Universal. Usar el mismo orden para Estable y Beta.
Ejemplo de secuencia `1.0.0/1000`, `1.1.0-beta.1/1001`,
`1.1.0/1002`, si la identidad y sus códigos publicados lo permiten.
El workflow exige que el código supere el mínimo inventariado por el dueño
y el de las Releases oficiales, incluidos los borradores. Mantener el
comentario `<!-- opus-version-code: N -->` del borrador en la publicación.
Antes de retirar un borrador con APK que ya circuló, registrar su código en
`OPUS_VERSION_CODE_FLOOR`. Una reversión funcional usa otro código superior.

## Custodia a cargo del propietario

Si ya existe una clave oficial OPUS recuperable, verificar su identidad y
custodia antes de generar otra. No se identificó una credencial de producción
en el entorno de trabajo. La firma de depuración o de una ejecución de Actions
no acredita una clave oficial. Una vez distribuida la primera versión oficial,
las siguientes deben usar su misma clave.

Usar JDK 21 en una computadora privada y generar la clave fuera del repositorio.
Los siguientes comandos solicitan la contraseña de forma interactiva:

```bash
umask 077
keytool -genkeypair -storetype PKCS12 -keystore opus-official.keystore \
  -alias opus-official -keyalg RSA -keysize 4096 -sigalg SHA256withRSA \
  -validity 15000 -dname "CN=OPUS Official Release,O=OPUS"
keytool -exportcert -rfc -storetype PKCS12 -keystore opus-official.keystore \
  -alias opus-official -file opus-official-public.pem
keytool -printcert -file opus-official-public.pem
```

`opus-official.keystore` es el almacén privado de claves. Para PKCS12, usar una
contraseña larga y única que protege tanto el almacén como su entrada.
Guardar dos copias cifradas e independientes del archivo y guardar la contraseña
en el gestor de contraseñas del propietario, en un registro separado. Registrar
el alias y la huella SHA-256 pública. Confirmar la recuperación periódicamente
abriendo una copia con `keytool -list -v -keystore opus-official.keystore` y comparando
su SHA-256 con el certificado público. Compartir solo el PEM y la huella si
se necesita verificar una firma. Las IAs operan el workflow con autorización
del propietario.

### Configuración de GitHub por el propietario

Crear los entornos **opus-production-signing** y **opus-release-draft** bajo
Settings → Environments. Restringir ambos a `main` y configurar al propietario
como revisor obligatorio. Activar la prevención de autoaprobación cuando la
configuración y el plan de GitHub lo permitan. Proteger `main` y revisar los
cambios del workflow y de Gradle. Si el repositorio no puede exigir revisiones
de entornos, mantener la operación bajo control del propietario hasta habilitar
una protección equivalente.

Configurar los siguientes valores en **opus-production-signing**:

| Tipo | Nombre | Valor |
|---|---|---|
| Secreto | `OPUS_KEYSTORE_BASE64` | Almacén privado codificado en Base64. |
| Secreto | `OPUS_STORE_PASSWORD` | Contraseña del almacén. |
| Secreto | `OPUS_KEY_PASSWORD` | Contraseña de la entrada, igual a la del almacén para la clave PKCS12 creada arriba. |
| Variable | `OPUS_KEY_ALIAS` | Por ejemplo, `opus-official`. |
| Variable | `OPUS_CERT_SHA256` | SHA-256 del certificado público, con o sin dos puntos. |
| Variable | `OPUS_VERSION_CODE_FLOOR` | Mayor código que ya se haya distribuido o reservado en la misma línea. Usar `0` si se confirma que la identidad oficial es nueva. |

Para configurar el almacén sin imprimir Base64 en una terminal o chat:

```bash
base64 < opus-official.keystore | tr -d '\n' | gh secret set OPUS_KEYSTORE_BASE64 \
  --env opus-production-signing --repo josiasromero030-a11y/OPUS
```

Para las contraseñas, usar el formulario privado de GitHub o la entrada
interactiva de `gh secret set`, evitando argumentos de línea de comandos y
registros. El certificado público y su huella sirven para auditar los APK.
La clave y la contraseña se mantienen en custodia del propietario y en los
secretos protegidos. El workflow restaura la clave en un archivo temporal de
permisos privados y lo borra al acabar el paso de firma.

## Operación de una publicación aprobada

1. Confirmar en `main` el SHA aprobado, el estado de las pruebas y el código
   reservado. Abrir **OPUS official release preparation** en Actions e introducir
   SemVer, código, notas de la versión y si se autorizó crear un borrador.
2. El propietario revisa la solicitud del entorno de firma. El workflow arma
   ARM64 FOSS Release y Universal FOSS Release y verifica que ambos sean
   `app.opus.music`, con las ABI previstas, el mismo código y la misma firma.
   La configuración de distribución oficial rechaza dependencias de firma
   ausentes, certificados inesperados y claves Debug.
3. Revisar los APK, `SHA256SUMS`, `opus-update.json` y las notas en Actions.
   Instalar primero en un dispositivo de pruebas y verificar una actualización
   desde la versión oficial anterior, cuando exista. `create_draft` pide
   otra aprobación en **opus-release-draft** y adjunta los APK sin comprimir
   dentro de ZIP a la Release. Las notas aparecen en el cuerpo de la Release.
4. Publicar el borrador solo tras autorización expresa. Verificar la lista
   pública de Releases y hacer una consulta manual desde la instalación
   anterior. El workflow termina en borrador y la publicación se hace desde
   GitHub por decisión del propietario. Conservar atribuciones y el registro de
   códigos al editar las notas.

## Validación reproducible

El workflow **OPUS updater Android QA** usa dos versiones optimizadas de
identidad aislada y una clave de depuración desechable compartida entre ellas.
Las pruebas de dispositivo alimentan la descarga con el APK firmado de prueba,
hacen pasar sus bytes por el mismo verificador, comprueban la notificación real
y autorizan la instalación en el instalador Android. Comprueban que el código
aumentó y persiste una marca de datos junto con un ajuste previo. Prueban también
un paquete distinto, código inferior, firma distinta y hash incorrecto. La
consulta real de una Release pública solo se puede validar cuando se apruebe su
publicación. Las pruebas unitarias cubren etiquetas y canales, ABI, selección
por tamaño y enlace oficial.

El flujo automático se inicia con el retraso existente y hace la red y las
sumas de comprobación fuera del hilo de interfaz. Las presentaciones comparten
el estado y el catálogo tiene caché y consulta única en curso. La búsqueda está
acotada a tres páginas de GitHub y seis manifiestos por canal. Los usuarios de
F-Droid y GMS mantienen su canal de distribución.
