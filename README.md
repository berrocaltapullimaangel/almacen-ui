# Tablero de despachos en Java · Almacén Perú

Este tablero complementa [Inventario Perú](https://github.com/berrocaltapullimaangel/inventario-peru). Permite preparar pedidos y registrar sus salidas con un catálogo ficticio. Java recibe los formularios, calcula las existencias y genera el tablero HTML. Los pedidos se guardan en un archivo local del servidor y se recuperan al reiniciar.

## Cómo ejecutarlo

Con JDK 21, ejecuta desde la raíz del repositorio:

```sh
java src/Almacen.java
```

Abre `http://127.0.0.1:3003`. El servidor usa `datos/pedidos.properties` para guardar los cambios. Para usar otro puerto y otro archivo, ejecuta por ejemplo `java src/Almacen.java 3004 datos/prueba.properties`.

## Demo para la entrevista

1. Crea un pedido de 5 cajas para «Tienda Este». Las unidades pasan de disponibles a reservadas.
2. Marca el pedido como listo. La cantidad reservada se mantiene.
3. Registra la salida. Las unidades pasan de reservadas a salidas sin descontarse dos veces.
4. Reinicia el servidor y comprueba que el pedido sigue en **Despachado**.

El ejemplo utiliza el servidor HTTP incluido en Java y HTML y CSS para la interfaz. El catálogo y los pedidos son independientes de la hoja de Inventario Perú. Esta versión se ejecuta localmente con Java.
