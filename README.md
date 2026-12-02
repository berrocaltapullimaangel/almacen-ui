# Tablero de despachos · Almacén Perú

Demo de almacén que complementa [Inventario Perú](https://github.com/berrocaltapullimaangel/inventario-peru). Mientras ese proyecto consulta existencias y registra movimientos, este tablero muestra cómo preparar un pedido y registrar su salida. Usa un catálogo ficticio y guarda los pedidos en el navegador.

## Cómo probarlo

Ejecuta en la raíz del repositorio:

```sh
python3 -m http.server 3002 --bind 127.0.0.1
```

Abre `http://127.0.0.1:3002` en el navegador.

1. Crea un pedido de 5 cajas para «Tienda Este». Las unidades pasan de disponibles a reservadas.
2. Marca el pedido como listo. La cantidad reservada se mantiene.
3. Registra la salida. Las unidades pasan de reservadas a salidas, sin volver a descontarse.
4. Recarga la página y comprueba que el pedido sigue en **Despachado**.

El tablero usa HTML, CSS y JavaScript. El stock disponible se calcula restando las reservas y las salidas al stock inicial. Los datos de la demo son independientes de la hoja de Inventario Perú.
