# Agente Teléfono

App Android para el teléfono (y después el reloj Wear OS). Muestra unos ojos pixelados y ejecuta pedidos de texto con intents del reloj del teléfono.

## Pedidos que entiende (versión 0.1)

- `timer de 5 minutos`
- `alarma a las 7` o `alarma a las 7:30`
- `recordame en 20 minutos sacar la ropa de la lavadora`

Todo corre en el teléfono. No usa internet ni modelos todavía.

## Instalar la app

1. Entrá a la pestaña **Actions** de este repositorio y abrí la última ejecución de **Build APK**.
2. En la sección **Artifacts**, descargá `agente-telefono-debug` y descomprimilo. Adentro está `app-debug.apk`.
3. Pasá el APK al teléfono (por cable, Drive o correo).
4. En el Motorola, abrí el archivo. Si lo pide, activá **Instalar apps desconocidas** para la app que lo abre.
5. Abrí **Agente** y probá un pedido.

## Estructura

- `EyesView.kt`: ojos pixelados con transiciones y parpadeo.
- `Commands.kt`: interpreta el pedido y lanza el intent correspondiente.
- `MainActivity.kt`: pantalla con ojos, campo de texto y respuesta.
- `.github/workflows/build.yml`: compila el APK en GitHub.

## Próximos pasos

- Integrar Gemma 4 E2B para entender pedidos libres.
- Entrada por voz.
- App para Wear OS que se conecte con esta app del teléfono.
