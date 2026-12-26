/* Guardian Familiar - panel del padre/madre.
   Se conecta a la misma base de datos que la tablet y le manda ordenes. */

import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  getAuth, signInWithEmailAndPassword, signOut, onAuthStateChanged,
  setPersistence, browserLocalPersistence
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {
  getDatabase, ref, onValue, update, set, serverTimestamp, off, query, limitToLast
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-database.js";
import { firebaseConfig, hayConfig, leerConfigDeTexto, guardarConfig } from "./firebase-config.js?v=2";

const $  = (s) => document.querySelector(s);
const $$ = (s) => Array.from(document.querySelectorAll(s));

/* Firebase solo se arranca cuando ya hay un proyecto configurado.
   Si lo hicieramos siempre, la primera visita reventaria aqui mismo con
   auth/invalid-api-key y no llegaria a registrarse ningun boton: ni
   siquiera el que sirve para guardar la configuracion. */
let app = null, auth = null, db = null, errorArranque = "";

if (hayConfig) {
  try {
    app  = initializeApp(firebaseConfig);
    auth = getAuth(app);
    db   = getDatabase(app);
  } catch (e) {
    errorArranque = "Esa configuracion no es valida: " + (e.code || e.message);
    app = null; auth = null; db = null;
  }
}

let uid = null;
let deviceId = null;
let suscripciones = [];
let reglasActuales = {};
let appsTablet = [];
let usoHoy = [];

const DIAS = ["Lun", "Mar", "Mie", "Jue", "Vie", "Sab", "Dom"];

/* ============ Utilidades ============ */

function aviso(texto) {
  const t = $("#toast");
  t.textContent = texto;
  t.classList.add("show");
  clearTimeout(aviso._t);
  aviso._t = setTimeout(() => t.classList.remove("show"), 2600);
}

function minutosATexto(m) {
  if (m === null || m === undefined || m < 0) return "--";
  if (m < 60) return m + " min";
  const h = Math.floor(m / 60), r = m % 60;
  return r === 0 ? h + " h" : h + " h " + r + " min";
}

function haceCuanto(ts) {
  if (!ts) return "--";
  const s = Math.floor((Date.now() - ts) / 1000);
  if (s < 60) return "hace un momento";
  if (s < 3600) return "hace " + Math.floor(s / 60) + " min";
  if (s < 86400) return "hace " + Math.floor(s / 3600) + " h";
  return new Date(ts).toLocaleDateString("es");
}

function fechaClave(d) {
  const z = (n) => String(n).padStart(2, "0");
  return d.getFullYear() + "-" + z(d.getMonth() + 1) + "-" + z(d.getDate());
}

function escapar(s) {
  return String(s ?? "").replace(/[&<>"']/g, (c) =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

function limpiarSuscripciones() {
  suscripciones.forEach((r) => off(r));
  suscripciones = [];
}

function escuchar(referencia, cb) {
  onValue(referencia, cb);
  suscripciones.push(referencia);
}

/* ============ Configuracion del proyecto ============ */

// La primera vez no hay proyecto: abrimos el formulario en vez de dejar
// que el usuario choque contra un error de red sin explicacion.
if (!hayConfig) {
  $("#cfgBox").open = true;
  $("#cfgMsg").textContent = "Pega aqui los datos de tu proyecto para empezar.";
} else if (errorArranque) {
  $("#cfgBox").open = true;
  $("#cfgMsg").textContent = errorArranque + " - pega el bloque otra vez.";
} else {
  $("#cfgMsg").textContent = "Proyecto actual: " + (firebaseConfig.projectId || "sin nombre");
}

$("#btnSaveCfg").addEventListener("click", () => {
  const cfg = leerConfigDeTexto($("#cfgText").value);
  if (!cfg) {
    $("#cfgMsg").textContent = "No encuentro apiKey, appId ni databaseURL en ese texto.";
    return;
  }
  guardarConfig(cfg);
  $("#cfgMsg").textContent = "Guardado. Recargando...";
  location.reload();
});

/* ============ Entrar y salir ============ */

$("#btnLogin").addEventListener("click", async () => {
  const email = $("#email").value.trim();
  const pass = $("#pass").value;
  $("#loginError").textContent = "";
  if (!auth) {
    $("#loginError").textContent = hayConfig
      ? "La configuracion guardada no sirve. Pega el bloque otra vez, ahi abajo."
      : "Configura primero tu proyecto, ahi abajo.";
    $("#cfgBox").open = true;
    return;
  }
  if (!email || !pass) { $("#loginError").textContent = "Escribe el correo y la contrasena."; return; }
  $("#btnLogin").disabled = true;
  try {
    await setPersistence(auth, browserLocalPersistence);
    await signInWithEmailAndPassword(auth, email, pass);
  } catch (e) {
    $("#loginError").textContent = mensajeError(e.code);
  } finally {
    $("#btnLogin").disabled = false;
  }
});

$("#pass").addEventListener("keydown", (e) => { if (e.key === "Enter") $("#btnLogin").click(); });

function mensajeError(code) {
  switch (code) {
    case "auth/invalid-email":     return "Ese correo no tiene buena pinta.";
    case "auth/user-not-found":
    case "auth/wrong-password":
    case "auth/invalid-credential": return "Correo o contrasena incorrectos.";
    case "auth/too-many-requests": return "Demasiados intentos. Espera un minuto.";
    case "auth/network-request-failed": return "Sin conexion a internet.";
    default: return "No se pudo entrar (" + code + ").";
  }
}

$("#btnLogout").addEventListener("click", () => { if (auth) signOut(auth); });

if (auth) onAuthStateChanged(auth, (user) => {
  limpiarSuscripciones();
  if (user) {
    uid = user.uid;
    $("#login").hidden = true;
    $("#panel").hidden = false;
    cargarDispositivos();
  } else {
    uid = null;
    deviceId = null;
    $("#login").hidden = false;
    $("#panel").hidden = true;
  }
});

/* ============ Dispositivos ============ */

function cargarDispositivos() {
  const r = ref(db, "u/" + uid + "/devices");
  escuchar(r, (snap) => {
    const datos = snap.val() || {};
    const ids = Object.keys(datos);
    const sel = $("#deviceSel");
    sel.innerHTML = ids.length
      ? ids.map((id) => `<option value="${escapar(id)}">${escapar(datos[id].name || id)}</option>`).join("")
      : `<option value="">Ninguna tablet vinculada</option>`;

    if (!ids.length) {
      $("#connLine").textContent = "Abre la app en la tablet y vinculala con esta misma cuenta.";
      return;
    }
    if (!deviceId || !ids.includes(deviceId)) {
      deviceId = ids[0];
      sel.value = deviceId;
      engancharDispositivo();
    } else {
      sel.value = deviceId;
    }
  });
}

$("#deviceSel").addEventListener("change", (e) => {
  deviceId = e.target.value;
  engancharDispositivo();
});

function rutaDisp(sub) {
  return ref(db, "u/" + uid + "/devices/" + deviceId + (sub ? "/" + sub : ""));
}

function engancharDispositivo() {
  if (!deviceId) return;
  $("#sId").textContent = deviceId;

  escuchar(rutaDisp("state"), (s) => pintarEstado(s.val() || {}));
  escuchar(rutaDisp("config"), (s) => { reglasActuales = s.val() || {}; pintarReglas(); });
  escuchar(rutaDisp("apps"), (s) => { appsTablet = normalizarApps(s.val()); pintarApps(); });
  escuchar(query(rutaDisp("events"), limitToLast(40)), (s) => pintarEventos(s.val() || {}));

  escuchar(rutaDisp("usage/" + fechaClave(new Date())), (s) => {
    usoHoy = normalizarUso(s.val());
    pintarUsoHoy();
  });

  cargarSemana();
}

function normalizarApps(v) {
  if (!v) return [];
  const lista = Array.isArray(v) ? v : Object.values(v);
  return lista.filter(Boolean).filter((a) => a && a.pkg);
}

function normalizarUso(v) {
  if (!v || !v.apps) return [];
  const lista = Array.isArray(v.apps) ? v.apps : Object.values(v.apps);
  return lista.filter(Boolean).sort((a, b) => (b.min || 0) - (a.min || 0));
}

/* ============ Estado ============ */

function pintarEstado(s) {
  const bloqueada = !!s.locked;
  const online = !!s.online;

  // El color nunca va solo: siempre acompanado de icono y palabra
  $("#tLock").textContent = bloqueada ? "⛔ Bloqueada" : "✓ Libre";
  $("#tLock").className = "tile-value " + (bloqueada ? "state-critical" : "state-good");
  $("#tLockWhy").textContent = bloqueada ? (s.lockReason || "") : "Puede usarla";

  $("#tUsed").textContent = minutosATexto(s.usedTodayMin ?? 0);
  $("#tUsedSub").textContent = (s.extraTodayMin > 0) ? ("incluye +" + s.extraTodayMin + " min extra") : "pantalla hoy";

  const quedan = s.remainingMin;
  if (quedan === undefined || quedan === null || quedan < 0) {
    $("#tLeft").textContent = "Sin limite";
    $("#tLeft").className = "tile-value";
    $("#tLeftSub").textContent = "no hay tope diario";
  } else {
    $("#tLeft").textContent = minutosATexto(quedan);
    $("#tLeft").className = "tile-value " + (quedan <= 10 ? "state-warning" : "");
    $("#tLeftSub").textContent = quedan <= 10 ? "⚠ queda poco" : "hasta el tope de hoy";
  }

  const bat = s.battery;
  $("#tBat").textContent = (bat >= 0 && bat !== undefined) ? bat + "%" : "--";
  $("#tBat").className = "tile-value " + (bat >= 0 && bat < 15 && !s.charging ? "state-warning" : "");
  $("#tBatSub").textContent = s.charging ? "⚡ cargando" : (bat < 15 ? "⚠ poca bateria" : "sin cargador");

  $("#sApp").textContent = s.currentAppName || s.currentApp || "--";
  $("#sOnline").textContent = online ? "✓ Conectada" : "⛔ Sin conexion";
  $("#sOnline").className = online ? "state-good" : "state-critical";
  $("#sSeen").textContent = haceCuanto(s.lastSeen);

  $("#connLine").textContent = online
    ? (bloqueada ? "Bloqueada - " + (s.lockReason || "") : "Conectada y en uso")
    : "Sin conexion - " + haceCuanto(s.lastSeen);
}

/* ============ Ordenes ============ */

async function mandarOrden(accion, valor) {
  if (!deviceId) { aviso("No hay tablet seleccionada"); return; }
  try {
    await set(rutaDisp("cmd"), { action: accion, value: valor || 0, ts: Date.now() });
    aviso("Orden enviada");
  } catch (e) {
    aviso("No se pudo enviar: " + e.message);
  }
}

$("#btnLock").addEventListener("click", async () => {
  await update(rutaDisp("config"), { bloqueoManual: true });
  mandarOrden("lock", 0);
});

$("#btnUnlock").addEventListener("click", async () => {
  await update(rutaDisp("config"), { bloqueoManual: false });
  mandarOrden("unlock", 0);
});

$$("[data-grant]").forEach((b) =>
  b.addEventListener("click", async () => {
    await update(rutaDisp("config"), { bloqueoManual: false });
    mandarOrden("grant_time", parseInt(b.dataset.grant, 10));
  })
);

/* ---- Modo mantenimiento ----
   Para cuando la tablet la usas tu: deja de aplicar limites y te permite
   instalar, sin tener que entrar a las reglas y acordarte de volver atras. */
function pintarMantenimiento(activo) {
  const b = $("#btnMantenimiento");
  if (!b) return;
  b.textContent = "Modo mantenimiento: " + (activo ? "ENCENDIDO" : "APAGADO");
  b.classList.toggle("on", activo);
  $("#mantMsg").textContent = activo
    ? "Sin limites ni horarios. Acuerdate de apagarlo."
    : "";
}

$("#btnMantenimiento").addEventListener("click", async () => {
  const nuevo = !reglasActuales.pausado;
  try {
    await update(rutaDisp("config"), { pausado: nuevo });
    reglasActuales.pausado = nuevo;
    $("#rPausado").checked = nuevo;
    pintarMantenimiento(nuevo);
    aviso(nuevo ? "Modo mantenimiento encendido" : "Reglas otra vez en marcha");
  } catch (e) {
    $("#mantMsg").textContent = "No se pudo cambiar: " + e.message;
  }
});

$("#btnResetExtra").addEventListener("click", () => mandarOrden("reset_extra", 0));
$("#btnRefreshApps").addEventListener("click", () => mandarOrden("refresh_apps", 0));

/* ============ Reglas ============ */

function pintarReglas() {
  const r = reglasActuales;
  $("#rLimite").value = r.limiteDiarioMin ?? 0;
  $("#rDormir").value = r.horaDormir || "";
  $("#rDespertar").value = r.horaDespertar || "";
  $("#rSoloPermitidas").checked = !!r.soloPermitidas;
  $("#rPausado").checked = !!r.pausado;
  $("#rMensaje").value = r.mensaje || "";
  $("#rPalabraClave").value = r.palabraClave || "";
  $("#rNombreAdulto").value = r.nombreAdulto || "mama";
  // Si nunca se ha tocado, va activado: mas vale pasarse que quedarse corto
  $("#rBloquearInstalaciones").checked = r.bloquearInstalaciones !== false;
  pintarMantenimiento(!!r.pausado);

  const porDia = r.limitePorDia || {};
  $("#porDia").innerHTML = DIAS.map((d, i) => {
    const n = i + 1;
    const v = porDia[n] ?? porDia[String(n)] ?? "";
    return `<div class="dia-row"><span>${d}</span>
      <input type="number" min="0" max="1440" step="5" inputmode="numeric"
             data-dia="${n}" value="${v}" placeholder="general"></div>`;
  }).join("");
}

$("#btnGuardar").addEventListener("click", async () => {
  const porDia = {};
  $$("[data-dia]").forEach((i) => {
    const v = i.value.trim();
    if (v !== "") porDia[i.dataset.dia] = Math.max(0, parseInt(v, 10) || 0);
  });

  const datos = {
    limiteDiarioMin: Math.max(0, parseInt($("#rLimite").value, 10) || 0),
    limitePorDia: porDia,
    horaDormir: $("#rDormir").value || "",
    horaDespertar: $("#rDespertar").value || "",
    soloPermitidas: $("#rSoloPermitidas").checked,
    pausado: $("#rPausado").checked,
    mensaje: $("#rMensaje").value.trim(),
    // El codigo va por el teclado numerico de la tablet: solo digitos
    palabraClave: $("#rPalabraClave").value.replace(/[^0-9]/g, ""),
    nombreAdulto: $("#rNombreAdulto").value.trim() || "mama",
    bloquearInstalaciones: $("#rBloquearInstalaciones").checked
  };

  try {
    await update(rutaDisp("config"), datos);
    $("#saveMsg").textContent = "Guardado. La tablet ya lo sabe.";
    aviso("Reglas guardadas");
    setTimeout(() => { $("#saveMsg").textContent = ""; }, 4000);
  } catch (e) {
    $("#saveMsg").textContent = "Error al guardar: " + e.message;
  }
});

/* ============ Apps ============ */

$("#appSearch").addEventListener("input", pintarApps);
$("#verSistema").addEventListener("change", pintarApps);

function pintarApps() {
  const buscar = $("#appSearch").value.trim().toLowerCase();
  const verSistema = $("#verSistema").checked;
  const bloqueadas = new Set(reglasActuales.appsBloqueadas || []);
  const permitidas = new Set(reglasActuales.appsPermitidas || []);
  const limites = {};
  (reglasActuales.limitesPorApp || []).forEach((l) => { if (l && l.pkg) limites[l.pkg] = l.min; });

  const lista = appsTablet
    .filter((a) => verSistema || !a.system)
    .filter((a) => !buscar || (a.name || "").toLowerCase().includes(buscar) || a.pkg.includes(buscar));

  if (!lista.length) {
    $("#appList").innerHTML = `<p class="muted small">Todavia no ha llegado la lista de apps.
      Comprueba que la tablet esta conectada y pulsa el boton de abajo.</p>`;
    return;
  }

  const modoBlanca = !!reglasActuales.soloPermitidas;

  $("#appList").innerHTML = lista.map((a) => {
    const marcada = modoBlanca ? permitidas.has(a.pkg) : bloqueadas.has(a.pkg);
    const etiqueta = modoBlanca ? "Permitir" : "Bloquear";
    const clase = "pill " + (modoBlanca ? "allow " : "") + (marcada ? "on" : "");
    return `<div class="app-row">
      <div>
        <div class="app-name">${escapar(a.name || a.pkg)}</div>
        <div class="app-pkg">${escapar(a.pkg)}</div>
      </div>
      <div class="app-ctrl">
        <input type="number" min="0" max="1440" step="5" placeholder="min"
               data-lim="${escapar(a.pkg)}" value="${limites[a.pkg] ?? ""}"
               title="Minutos al dia para esta app" aria-label="Minutos al dia">
        <button class="${clase}" data-toggle="${escapar(a.pkg)}">${etiqueta}</button>
      </div>
    </div>`;
  }).join("");

  $$("[data-toggle]").forEach((b) =>
    b.addEventListener("click", () => alternarApp(b.dataset.toggle)));
  $$("[data-lim]").forEach((i) =>
    i.addEventListener("change", () => guardarLimiteApp(i.dataset.lim, i.value)));
}

async function alternarApp(pkg) {
  const campo = reglasActuales.soloPermitidas ? "appsPermitidas" : "appsBloqueadas";
  const actual = new Set(reglasActuales[campo] || []);
  if (actual.has(pkg)) actual.delete(pkg); else actual.add(pkg);
  await update(rutaDisp("config"), { [campo]: Array.from(actual) });
  aviso(actual.has(pkg) ? "Marcada" : "Desmarcada");
}

async function guardarLimiteApp(pkg, valor) {
  const lista = (reglasActuales.limitesPorApp || []).filter((l) => l && l.pkg !== pkg);
  const min = parseInt(valor, 10);
  if (!isNaN(min) && min > 0) lista.push({ pkg: pkg, min: min });
  await update(rutaDisp("config"), { limitesPorApp: lista });
  aviso("Limite guardado");
}

/* ============ Graficas de uso ============ */

function pintarUsoHoy() {
  const cont = $("#chartHoy");
  if (!usoHoy.length) {
    cont.innerHTML = "";
    $("#chartHoyEmpty").textContent = "Todavia no hay uso registrado hoy.";
    $("#tablaUso").querySelector("tbody").innerHTML = "";
    return;
  }
  $("#chartHoyEmpty").textContent = "";

  // Una sola serie: un unico tono azul, sin leyenda. El valor va junto a la barra.
  const top = usoHoy.slice(0, 10);
  const max = Math.max(...top.map((a) => a.min || 0), 1);

  cont.innerHTML = top.map((a) => {
    const pct = Math.round(((a.min || 0) / max) * 100);
    return `<div class="bar-row" title="${escapar(a.name)}: ${minutosATexto(a.min)}">
      <div class="bar-name">${escapar(a.name || a.pkg)}</div>
      <div class="bar-track"><div class="bar-fill" style="width:${pct}%"></div></div>
      <div class="bar-val">${a.min}m</div>
    </div>`;
  }).join("");

  // La tabla da el dato exacto y sirve de alternativa accesible a la grafica
  $("#tablaUso").querySelector("tbody").innerHTML = usoHoy.map((a) =>
    `<tr><td>${escapar(a.name || a.pkg)}</td><td>${minutosATexto(a.min)}</td></tr>`
  ).join("");
}

function cargarSemana() {
  const dias = [];
  for (let i = 6; i >= 0; i--) {
    const d = new Date();
    d.setDate(d.getDate() - i);
    dias.push({ clave: fechaClave(d), etiqueta: DIAS[(d.getDay() + 6) % 7], min: 0 });
  }
  const pintar = () => {
    const max = Math.max(...dias.map((d) => d.min), 1);
    $("#chartSemana").innerHTML =
      `<div class="col-chart">` +
      dias.map((d) => {
        const h = Math.round((d.min / max) * 100);
        return `<div class="col" title="${d.etiqueta}: ${minutosATexto(d.min)}">
          <div class="col-val">${d.min > 0 ? d.min : ""}</div>
          <div class="col-fill" style="height:${h}%"></div>
        </div>`;
      }).join("") +
      `</div><div class="col-labels">` +
      dias.map((d) => `<div class="col-label">${d.etiqueta}</div>`).join("") +
      `</div>`;
  };
  pintar();

  dias.forEach((d) => {
    const r = rutaDisp("usage/" + d.clave + "/totalMin");
    escuchar(r, (s) => { d.min = s.val() || 0; pintar(); });
  });
}

/* ============ Avisos ============ */

function pintarEventos(datos) {
  const lista = Object.values(datos || {})
    .filter(Boolean)
    .sort((a, b) => (b.ts || 0) - (a.ts || 0));

  if (!lista.length) {
    $("#eventList").innerHTML = `<p class="muted small">Sin avisos por ahora.</p>`;
    return;
  }
  $("#eventList").innerHTML = lista.map((e) => {
    const alerta = e.type === "alerta";
    return `<div class="event ${alerta ? "alerta" : ""}">
      <div>${alerta ? "⚠ " : ""}${escapar(e.text)}</div>
      <div class="event-time">${haceCuanto(e.ts)}</div>
    </div>`;
  }).join("");
}

/* ============ Pestanas ============ */

$$(".tab").forEach((t) =>
  t.addEventListener("click", () => {
    $$(".tab").forEach((x) => x.classList.remove("active"));
    t.classList.add("active");
    $$(".tabpane").forEach((p) => { p.hidden = true; });
    $("#tab-" + t.dataset.tab).hidden = false;
  })
);
