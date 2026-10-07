import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public class Almacen {
    private record Producto(String codigo, String nombre, int stockInicial) {}
    private record Stock(int disponible, int reservado, int salidas) {}
    private record Pedido(int id, String destino, Producto producto, int cantidad, Estado estado) {}

    private enum Estado {
        PREPARACION("En preparación", "Marcar listo"),
        LISTO("Listo para despachar", "Registrar salida"),
        DESPACHADO("Despachado", "");

        final String titulo;
        final String accion;

        Estado(String titulo, String accion) {
            this.titulo = titulo;
            this.accion = accion;
        }
    }

    private static final List<Producto> CATALOGO = List.of(
        new Producto("CAJ-01", "Caja de cartón", 80),
        new Producto("CIN-02", "Cinta de embalaje", 30),
        new Producto("ETI-03", "Rollo de etiquetas", 24)
    );

    private final Path archivo;
    private final String plantilla;
    private final String estilos;
    private List<Pedido> pedidos;

    private Almacen(Path archivo) throws IOException {
        this.archivo = archivo.toAbsolutePath();
        plantilla = Files.readString(Path.of("index.html"));
        estilos = Files.readString(Path.of("estilos.css"));
        pedidos = cargar();
    }

    public static void main(String[] args) throws IOException {
        int puerto = args.length == 0 ? 3003 : Integer.parseInt(args[0]);
        Path archivo = args.length < 2 ? Path.of("datos", "pedidos.properties") : Path.of(args[1]);
        Almacen almacen = new Almacen(archivo);
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", puerto), 0);
        servidor.createContext("/", almacen::atender);
        servidor.start();
        System.out.println("Almacén disponible en http://127.0.0.1:" + servidor.getAddress().getPort());
    }

    private synchronized void atender(HttpExchange peticion) throws IOException {
        try (peticion) {
            String ruta = peticion.getRequestURI().getPath();
            String metodo = peticion.getRequestMethod();

            if (metodo.equals("GET") && ruta.equals("/estilos.css")) {
                responder(peticion, 200, "text/css", estilos);
            } else if (metodo.equals("GET") && ruta.equals("/")) {
                String mensaje = switch (peticion.getRequestURI().getQuery() == null
                        ? "" : peticion.getRequestURI().getQuery()) {
                    case "creado" -> "Pedido creado y unidades reservadas.";
                    case "listo" -> "Pedido listo para despachar.";
                    case "salida" -> "Salida registrada.";
                    default -> "";
                };
                responder(peticion, 200, "text/html", pagina(mensaje));
            } else if (metodo.equals("POST") && (ruta.equals("/pedidos") || ruta.equals("/avanzar"))) {
                procesarFormulario(peticion, ruta);
            } else {
                responder(peticion, 404, "text/plain", "Página no encontrada.");
            }
        }
    }

    private void procesarFormulario(HttpExchange peticion, String ruta) throws IOException {
        String origin = peticion.getRequestHeaders().getFirst("Origin");
        String origenLocal = "http://127.0.0.1:" + peticion.getLocalAddress().getPort();
        String origenLocalhost = "http://localhost:" + peticion.getLocalAddress().getPort();
        if (origin != null && !origin.equals(origenLocal) && !origin.equals(origenLocalhost)) {
            responder(peticion, 403, "text/plain", "Origen no permitido.");
            return;
        }

        String resultado;
        try {
            Map<String, String> datos = leerFormulario(peticion);
            resultado = ruta.equals("/pedidos") ? crearPedido(datos) : avanzarPedido(datos);
        } catch (IllegalArgumentException error) {
            responder(peticion, 400, "text/html", pagina(error.getMessage()));
            return;
        } catch (IOException error) {
            responder(peticion, 500, "text/html", pagina("No se pudo guardar el cambio."));
            return;
        }
        peticion.getResponseHeaders().set("Location", "/?" + resultado);
        peticion.sendResponseHeaders(303, -1);
    }

    private Map<String, String> leerFormulario(HttpExchange peticion) throws IOException {
        byte[] cuerpo = peticion.getRequestBody().readNBytes(4097);
        if (cuerpo.length > 4096) throw new IllegalArgumentException("El formulario es demasiado grande.");

        Map<String, String> datos = new HashMap<>();
        for (String campo : new String(cuerpo, StandardCharsets.UTF_8).split("&")) {
            String[] partes = campo.split("=", 2);
            if (partes.length == 2) {
                datos.put(URLDecoder.decode(partes[0], StandardCharsets.UTF_8),
                          URLDecoder.decode(partes[1], StandardCharsets.UTF_8));
            }
        }
        return datos;
    }

    private String crearPedido(Map<String, String> datos) throws IOException {
        String destino = datos.getOrDefault("destino", "").strip();
        if (destino.isEmpty() || destino.length() > 60) {
            throw new IllegalArgumentException("Escribe un destino de hasta 60 caracteres.");
        }
        Producto producto = buscarProducto(datos.get("producto"));
        int cantidad = entero(datos.get("cantidad"), "Ingresa una cantidad entera mayor que cero.");
        int disponible = stock(producto).disponible();
        if (cantidad > disponible) {
            throw new IllegalArgumentException("Hay " + disponible + " unidades disponibles para este producto.");
        }

        int id = pedidos.stream().mapToInt(Pedido::id).max().orElse(0) + 1;
        List<Pedido> actualizados = new ArrayList<>(pedidos);
        actualizados.add(new Pedido(id, destino, producto, cantidad, Estado.PREPARACION));
        guardar(actualizados);
        return "creado";
    }

    private String avanzarPedido(Map<String, String> datos) throws IOException {
        int id = entero(datos.get("id"), "Pedido no válido.");
        List<Pedido> actualizados = new ArrayList<>(pedidos);
        for (int indice = 0; indice < actualizados.size(); indice++) {
            Pedido pedido = actualizados.get(indice);
            if (pedido.id() != id) continue;
            if (!pedido.estado().name().equals(datos.get("estado")) || pedido.estado() == Estado.DESPACHADO) {
                throw new IllegalArgumentException("El pedido ya cambió de estado.");
            }

            Estado siguiente = pedido.estado() == Estado.PREPARACION ? Estado.LISTO : Estado.DESPACHADO;
            actualizados.set(indice, new Pedido(id, pedido.destino(), pedido.producto(), pedido.cantidad(), siguiente));
            guardar(actualizados);
            return siguiente == Estado.LISTO ? "listo" : "salida";
        }
        throw new IllegalArgumentException("El pedido no existe.");
    }

    private static int entero(String valor, String mensaje) {
        try {
            int numero = Integer.parseInt(valor);
            if (numero > 0) return numero;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(mensaje);
        }
        throw new IllegalArgumentException(mensaje);
    }

    private static Producto buscarProducto(String codigo) {
        return CATALOGO.stream().filter(item -> item.codigo().equals(codigo)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Selecciona un producto válido."));
    }

    private Stock stock(Producto producto) {
        int reservado = 0;
        int salidas = 0;
        for (Pedido pedido : pedidos) {
            if (!pedido.producto().equals(producto)) continue;
            if (pedido.estado() == Estado.DESPACHADO) salidas += pedido.cantidad();
            else reservado += pedido.cantidad();
        }
        return new Stock(producto.stockInicial() - reservado - salidas, reservado, salidas);
    }

    private List<Pedido> cargar() throws IOException {
        if (Files.notExists(archivo)) {
            return List.of(
                new Pedido(1, "Tienda Centro", CATALOGO.get(0), 12, Estado.PREPARACION),
                new Pedido(2, "Tienda Norte", CATALOGO.get(1), 6, Estado.LISTO),
                new Pedido(3, "Tienda Sur", CATALOGO.get(2), 4, Estado.DESPACHADO)
            );
        }

        Properties datos = new Properties();
        datos.load(new ByteArrayInputStream(Files.readAllBytes(archivo)));
        List<Pedido> resultado = new ArrayList<>();
        int total = Integer.parseInt(datos.getProperty("total"));
        for (int id = 1; id <= total; id++) {
            String prefijo = id + ".";
            resultado.add(new Pedido(id, datos.getProperty(prefijo + "destino"),
                buscarProducto(datos.getProperty(prefijo + "producto")),
                Integer.parseInt(datos.getProperty(prefijo + "cantidad")),
                Estado.valueOf(datos.getProperty(prefijo + "estado"))));
        }
        return resultado;
    }

    private void guardar(List<Pedido> actualizados) throws IOException {
        Properties datos = new Properties();
        datos.setProperty("total", String.valueOf(actualizados.size()));
        for (Pedido pedido : actualizados) {
            String prefijo = pedido.id() + ".";
            datos.setProperty(prefijo + "destino", pedido.destino());
            datos.setProperty(prefijo + "producto", pedido.producto().codigo());
            datos.setProperty(prefijo + "cantidad", String.valueOf(pedido.cantidad()));
            datos.setProperty(prefijo + "estado", pedido.estado().name());
        }

        ByteArrayOutputStream contenido = new ByteArrayOutputStream();
        datos.store(contenido, null);
        Files.createDirectories(archivo.getParent());
        Path temporal = Files.createTempFile(archivo.getParent(), "pedidos-", ".tmp");
        try {
            Files.write(temporal, contenido.toByteArray());
            Files.move(temporal, archivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporal);
        }
        pedidos = actualizados;
    }

    private String pagina(String mensaje) {
        StringBuilder opciones = new StringBuilder();
        StringBuilder filas = new StringBuilder();
        for (Producto producto : CATALOGO) {
            Stock stock = stock(producto);
            opciones.append("<option value=\"%s\">%s (%d disp.)</option>".formatted(
                producto.codigo(), escapar(producto.nombre()), stock.disponible()));
            filas.append("<tr><td>%s<small>%s</small></td><td>%d</td><td>%d</td><td>%d</td></tr>".formatted(
                escapar(producto.nombre()), producto.codigo(), stock.disponible(), stock.reservado(), stock.salidas()));
        }

        StringBuilder tablero = new StringBuilder();
        for (Estado estado : Estado.values()) {
            List<Pedido> grupo = pedidos.stream().filter(pedido -> pedido.estado() == estado).toList();
            tablero.append("""
                <section class="panel columna">
                  <div class="titulo-columna"><h3>%s</h3><span>%d</span></div>
                """.formatted(estado.titulo, grupo.size()));
            if (grupo.isEmpty()) tablero.append("<p class=\"vacio\">Sin pedidos.</p>");
            for (Pedido pedido : grupo) tablero.append(tarjeta(pedido));
            tablero.append("</section>");
        }

        return plantilla.replace("{{OPCIONES}}", opciones.toString())
            .replace("{{EXISTENCIAS}}", filas.toString())
            .replace("{{MENSAJE}}", escapar(mensaje))
            .replace("{{TABLERO}}", tablero.toString());
    }

    private static String tarjeta(Pedido pedido) {
        String accion = "";
        if (pedido.estado() != Estado.DESPACHADO) {
            accion = """
                <form action="/avanzar" method="post">
                  <input type="hidden" name="id" value="%d">
                  <input type="hidden" name="estado" value="%s">
                  <button type="submit" aria-label="%s, pedido %d">%s</button>
                </form>
                """.formatted(pedido.id(), pedido.estado().name(), pedido.estado().accion,
                              pedido.id(), pedido.estado().accion);
        }
        return """
            <article class="pedido">
              <h3>%s</h3>
              <p>#%d · %s · %d unidades</p>
              %s
            </article>
            """.formatted(escapar(pedido.destino()), pedido.id(), escapar(pedido.producto().nombre()),
                          pedido.cantidad(), accion);
    }

    private static String escapar(String texto) {
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static void responder(HttpExchange peticion, int estado, String tipo, String texto) throws IOException {
        byte[] cuerpo = texto.getBytes(StandardCharsets.UTF_8);
        peticion.getResponseHeaders().set("Content-Type", tipo + "; charset=utf-8");
        peticion.getResponseHeaders().set("Cache-Control", "no-store");
        peticion.sendResponseHeaders(estado, cuerpo.length);
        peticion.getResponseBody().write(cuerpo);
    }
}
