# Solución de problemas

ScreenLoop funciona 100% en la red local sin internet. La TV escucha en el puerto TCP `8765` y usa mDNS (`_screenloop._tcp.`) y UDP `8766` para el descubrimiento. La mayoría de los fallos vienen de la red, del firewall del router o de restricciones de ahorro de energía del dispositivo.

## La app del teléfono no detecta la TV automáticamente

El teléfono intenta descubrir la TV por mDNS con `NsdManager` y, como respaldo, envía sondas UDP al puerto `8766`. Algunos routers o redes empresariales bloquean multicast y tráfico entre clientes.

- **Solución rápida:** en la TV pulsa **OK / Menú**, abre **Ajustes** y activa el **modo emparejamiento** para mostrar el **QR**, la IP y el PIN. En el teléfono usa **Escanear QR** o **IP manual**.
- Comprueba que la TV aparece en la lista **Pantallas en la red (mDNS)** de ScreenLoop Control. Si aparece pero no conecta, el problema es de conectividad TCP, no de descubrimiento.
- Si el router separa las bandas WiFi 2.4 GHz y 5 GHz en subredes distintas, conecta ambos dispositivos a la misma banda o red.

## Error de conexión o tiempo agotado incluso con IP manual

Revisa estos puntos en el router o punto de acceso:

1. **Misma red y subred:** el teléfono y la TV deben estar conectados al mismo WiFi/LAN. No uses una red de invitados (*Guest WiFi*).
2. **Aislamiento de clientes (AP / Client Isolation):** desactiva *AP Isolation* o *Client Isolation*. Con esa opción activa los dispositivos tienen internet pero no pueden verse entre sí.
3. **Reserva DHCP:** asigna una IP fija por MAC a la TV en el router para que no cambie después de un corte de luz.
4. **Doble router o repetidores:** asegúrate de que un repetidor no esté creando una subred NAT separada.
5. **Firewall del router:** confirma que el puerto TCP `8765` y el puerto UDP `8766` no están bloqueados entre dispositivos de la LAN.
6. **Dirección correcta:** la dirección mostrada en la TV tiene el formato `http://192.168.x.x:8765`. En IP manual puedes escribir `192.168.x.x` o `192.168.x.x:8765`; el puerto por defecto es `8765`.

## No aparecen el QR ni el PIN en la TV

Es el comportamiento normal cuando el modo emparejamiento está desactivado. Pulsa **OK** o **Menú** en el control remoto, entra en **Ajustes > Conexión** y activa **Emparejamiento**. El PIN caduca a los 5 minutos; si caduca, pulsa **Generar nuevo PIN**.

## El PIN es rechazado o la TV bloquea el emparejamiento

- El PIN tiene 6 dígitos y cambia al caducar o tras un emparejamiento correcto.
- Cada fallo consume un intento. Tras 5 fallos la TV bloquea el emparejamiento durante 60 segundos y genera un PIN nuevo.
- Si la TV está bloqueada, espera a que termine el contador o pulsa **Generar nuevo PIN** cuando el botón esté disponible.
- Comprueba que el teléfono está conectándose a la TV correcta si hay varias pantallas ScreenLoop en la red.

## La subida de videos se corta o falla

- ScreenLoop sube los videos en fragmentos de **4 MiB** y consulta `/api/videos/{id}/status` antes de continuar, por lo que reanuda desde el último fragmento guardado. Mantén la pantalla del teléfono despierta y la app abierta si el sistema es agresivo con el trabajo en segundo plano.
- Asegúrate de que la TV tenga espacio suficiente: ScreenLoop reserva 64 MiB libres para estabilidad del sistema y rechaza la subida con `507` si no hay margen.
- Formato recomendado: **MP4 (H.264 + AAC, 720p/1080p, 30 fps)**.
- Si la TV rechaza el archivo con error de checksum, vuelve a subirlo; si falla siempre, comprueba que el WiFi no esté corrompiendo la transferencia.
- Si la TV rechaza el archivo como no reproducible, conviértelo a H.264/AAC. La validación usa `MediaMetadataRetriever` antes de aceptar el video en la playlist.

## La TV queda en negro o no reproduce

- Entra en **Ajustes > Diagnóstico** para ver el último error y los registros.
- Pulsa **Recargar** desde la ficha de la pantalla en el teléfono o desde Ajustes.
- Verifica que la playlist tenga al menos un elemento activo. Los videos desactivados no se reproducen.
- Si el problema empezó tras subir un video nuevo, bórralo desde el teléfono; el reproductor salta archivos corruptos, pero puede tardar unos segundos en detectarlos.

## La TV no arranca ScreenLoop tras reiniciar

- ScreenLoop TV usa `BootReceiver` y un servicio en primer plano. Algunos fabricantes desactivan el arranque automático o aplican optimización de batería agresiva a apps instaladas por fuera de su tienda.
- Revisa los ajustes de batería o inicio automático del fabricante y permite que ScreenLoop TV se inicie con el sistema.
- Abre la app al menos una vez tras instalar para que Android registre el receptor de arranque.
- Si el dispositivo usa un perfil restringido o un launcher de kiosco, añade ScreenLoop TV a la lista de apps permitidas.

## El modo ambiente no muestra las imágenes laterales

- Las imágenes laterales solo se muestran en el modo de video **Ambiente**.
- Súbelas desde la ficha de la pantalla en ScreenLoop Control, no desde la TV. La TV muestra el estado en **Ajustes > Pantalla**.
- Se aceptan imágenes válidas de hasta 10 MiB. Si la imagen no se carga, prueba con PNG o JPEG estándar.
- Ajusta la escala y el encaje en Ajustes de la TV si la imagen se recorta o queda pequeña.

## El teléfono olvidó la pantalla o hay que revocar un acceso

- Desde el teléfono, elimina la pantalla de **Mis pantallas**. La app intenta llamar a `POST /api/unpair` para revocar su token en la TV.
- Si el teléfono ya no tiene acceso a la TV, abre **Ajustes > Teléfonos** en la TV y pulsa **Revocar** junto al dispositivo correspondiente.
- Para vincular de nuevo el teléfono, activa el modo emparejamiento en la TV y repite el proceso con un PIN nuevo.

## Recopilar información para un reporte

Si el problema persiste, incluye en el issue:

- Modelo de TV o dispositivo y versión de Android.
- Versión de ScreenLoop TV y ScreenLoop Control.
- Si usas Ethernet o WiFi, y si hay routers, repetidores o VLANs implicados.
- Pasos exactos para reproducirlo.
- Captura del **Modo Diagnóstico** de la TV y, si es posible, salida de `adb logcat` filtrada por `screenloop`.
