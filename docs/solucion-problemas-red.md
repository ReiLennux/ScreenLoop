# Solución de problemas de red

ScreenLoop funciona 100% en tu red local sin internet, pero requiere que teléfono y Fire TV puedan comunicarse directamente por TCP en el puerto `8765`.

## 1. La app del teléfono no detecta la Fire TV automáticamente

mDNS (`_screenloop._tcp.`) depende de paquetes multicast en la red local. Algunos routers o redes empresariales lo bloquean.

- **Solución rápida:** en la Fire TV pulsa **OK / Menú**, abre **Ajustes** y activa el **modo emparejamiento** para mostrar el **QR** y la IP (`http://192.168.x.x:8765`). En el teléfono usa **Escanear QR** o **IP manual**.

## 2. Error de conexión o tiempo agotado incluso con IP manual

Revisa estos puntos en tu router o punto de acceso WiFi:

1. **Misma red y subred:** el teléfono y la Fire TV deben estar conectados al mismo WiFi/LAN. No uses una red "Invitados" (*Guest WiFi*).
2. **Aislamiento de clientes (AP / Client Isolation):** desactiva *AP Isolation* o *Client Isolation* en el router; cuando está activo, los dispositivos tienen internet pero no pueden verse entre sí.
3. **Reserva DHCP (IP fija):** asigna una IP estática por MAC a la Fire TV en el router para que no cambie después de un corte de luz.
4. **Doble router / repetidores:** asegúrate de que un repetidor no esté creando una subred NAT separada.

## 3. La subida de videos se corta a la mitad

- ScreenLoop sube los videos en fragmentos de **4 MB** y consulta `/api/videos/{id}/status` antes de continuar, por lo que reanuda desde el último fragmento guardado.
- Asegúrate de que la Fire TV tenga espacio suficiente (ScreenLoop reserva 64 MB libres para estabilidad del sistema).
- Formato recomendado para Fire TV Serie 2: **MP4 (H.264 + AAC, 720p/1080p, 30 fps)**.
