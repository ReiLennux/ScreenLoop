# Política de seguridad

## Versiones soportadas

La línea `0.1.x` en `main` recibe correcciones de seguridad. Las builds de Pull Request (`pr-*`) son artefactos temporales de prueba y no deben usarse en producción.

## Modelo de amenaza

ScreenLoop está diseñado para funcionar en una red local de confianza:

- El servidor HTTP de la TV escucha en `0.0.0.0:8765` sin TLS.
- El emparejamiento se activa manualmente en la TV y el PIN caduca a los 5 minutos.
- Los endpoints de gestión requieren un Bearer token revocable.
- `/api/info` y `/api/pair` son públicos por diseño dentro de la red local.
- Las configuraciones y tokens guardados en disco se cifran con AES-GCM.
- No hay cuentas de usuario, telemetría ni conexiones a servidores externos.

No expongas el puerto `8765` a internet ni lo publiques mediante port forwarding. Para redes compartidas, aísla la TV y los teléfonos de control en una VLAN o red dedicada.

## Reportar una vulnerabilidad

No abras un issue público para vulnerabilidades. Usa el formulario privado de **Settings > Security > Report a vulnerability** del repositorio de GitHub o contacta al mantenedor por los canales indicados en su perfil de GitHub.

Incluye en el reporte:

- Descripción de la vulnerabilidad y su impacto.
- Pasos para reproducirla o prueba de concepto.
- Versiones de ScreenLoop TV y ScreenLoop Control afectadas.
- Condiciones de red necesarias para explotarla.
- Si lo deseas, una propuesta de corrección.

Se revisará el reporte y se coordinará la corrección y la divulgación antes de publicar detalles. No se debe incluir información sensible real en issues públicos, capturas o registros.
