const catalogo = [
  { codigo: 'CAJ-01', nombre: 'Caja de cartón', inicial: 80 },
  { codigo: 'CIN-02', nombre: 'Cinta de embalaje', inicial: 30 },
  { codigo: 'ETI-03', nombre: 'Rollo de etiquetas', inicial: 24 },
];

const estados = [
  { id: 'preparacion', titulo: 'En preparación', accion: 'Marcar listo', siguiente: 'listo' },
  { id: 'listo', titulo: 'Listo para despachar', accion: 'Registrar salida', siguiente: 'despachado' },
  { id: 'despachado', titulo: 'Despachado' },
];

const clave = 'almacen-ui-pedidos-v1';
const formulario = document.querySelector('#formulario');
const destino = document.querySelector('#destino');
const producto = document.querySelector('#producto');
const cantidad = document.querySelector('#cantidad');
const existencias = document.querySelector('#existencias');
const tablero = document.querySelector('#tablero');
const mensaje = document.querySelector('#mensaje');
let pedidos = cargarPedidos();

function cargarPedidos() {
  try {
    const guardado = JSON.parse(localStorage.getItem(clave));
    if (Array.isArray(guardado)) return guardado;
  } catch {
    mensaje.textContent = 'No se pudieron recuperar los pedidos guardados.';
  }

  return [
    { id: 1, destino: 'Tienda Centro', codigo: 'CAJ-01', cantidad: 12, estado: 'preparacion' },
    { id: 2, destino: 'Tienda Norte', codigo: 'CIN-02', cantidad: 6, estado: 'listo' },
    { id: 3, destino: 'Tienda Sur', codigo: 'ETI-03', cantidad: 4, estado: 'despachado' },
  ];
}

function guardar(nuevosPedidos) {
  try {
    localStorage.setItem(clave, JSON.stringify(nuevosPedidos));
  } catch {
    mensaje.textContent = 'No se pudo guardar el cambio en el navegador.';
    return false;
  }
  pedidos = nuevosPedidos;
  renderizar();
  return true;
}

function calcularStock(item) {
  let reservado = 0;
  let salidas = 0;
  for (const pedido of pedidos) {
    if (pedido.codigo !== item.codigo) continue;
    if (pedido.estado === 'despachado') {
      salidas += pedido.cantidad;
    } else {
      reservado += pedido.cantidad;
    }
  }
  return { disponible: item.inicial - reservado - salidas, reservado, salidas };
}

function registrarAvance(pedido, estado) {
  const actualizados = pedidos.map(item =>
    item.id === pedido.id ? { ...item, estado: estado.siguiente } : item
  );
  if (guardar(actualizados)) {
    mensaje.textContent = estado.siguiente === 'despachado'
      ? 'Salida registrada.'
      : 'Pedido listo para despachar.';
  }
}

function crearTarjeta(pedido, estado) {
  const tarjeta = document.createElement('article');
  tarjeta.className = 'pedido';
  const titulo = document.createElement('h3');
  titulo.textContent = pedido.destino;
  const detalle = document.createElement('p');
  const item = catalogo.find(fila => fila.codigo === pedido.codigo);
  detalle.textContent = `#${pedido.id} · ${item.nombre} · ${pedido.cantidad} unidades`;
  tarjeta.append(titulo, detalle);

  if (estado.siguiente) {
    const boton = document.createElement('button');
    boton.type = 'button';
    boton.textContent = estado.accion;
    boton.setAttribute('aria-label', `${estado.accion}, pedido ${pedido.id}`);
    boton.addEventListener('click', () => registrarAvance(pedido, estado));
    tarjeta.append(boton);
  }
  return tarjeta;
}

function renderizar() {
  existencias.replaceChildren();
  const codigoSeleccionado = producto.value;
  producto.replaceChildren();
  for (const item of catalogo) {
    const stock = calcularStock(item);
    const fila = existencias.insertRow();
    const nombre = fila.insertCell();
    nombre.textContent = item.nombre;
    const codigo = document.createElement('small');
    codigo.textContent = item.codigo;
    nombre.append(codigo);
    fila.insertCell().textContent = stock.disponible;
    fila.insertCell().textContent = stock.reservado;
    fila.insertCell().textContent = stock.salidas;
    producto.add(new Option(`${item.nombre} (${stock.disponible} disp.)`, item.codigo));
  }
  if (codigoSeleccionado) producto.value = codigoSeleccionado;

  tablero.replaceChildren();
  for (const estado of estados) {
    const grupo = pedidos.filter(pedido => pedido.estado === estado.id);
    const columna = document.createElement('section');
    columna.className = 'panel columna';
    const cabecera = document.createElement('div');
    cabecera.className = 'titulo-columna';
    const titulo = document.createElement('h3');
    titulo.textContent = estado.titulo;
    const total = document.createElement('span');
    total.textContent = grupo.length;
    cabecera.append(titulo, total);
    columna.append(cabecera);
    if (grupo.length === 0) {
      const vacio = document.createElement('p');
      vacio.className = 'vacio';
      vacio.textContent = 'Sin pedidos.';
      columna.append(vacio);
    }
    for (const pedido of grupo) columna.append(crearTarjeta(pedido, estado));
    tablero.append(columna);
  }
}

formulario.addEventListener('submit', evento => {
  evento.preventDefault();
  const nombreDestino = destino.value.trim();
  const item = catalogo.find(fila => fila.codigo === producto.value);
  const unidades = cantidad.valueAsNumber;

  if (!nombreDestino) {
    mensaje.textContent = 'Escribe un destino.';
    destino.focus();
    return;
  }
  if (!Number.isInteger(unidades) || unidades < 1) {
    mensaje.textContent = 'Ingresa una cantidad entera mayor que cero.';
    return;
  }
  const { disponible } = calcularStock(item);
  if (unidades > disponible) {
    mensaje.textContent = `Hay ${disponible} unidades disponibles para este producto.`;
    return;
  }

  const id = Math.max(0, ...pedidos.map(pedido => pedido.id)) + 1;
  const nuevo = { id, destino: nombreDestino, codigo: item.codigo, cantidad: unidades, estado: 'preparacion' };
  if (guardar([...pedidos, nuevo])) {
    formulario.reset();
    mensaje.textContent = 'Pedido creado y unidades reservadas.';
  }
});

renderizar();
