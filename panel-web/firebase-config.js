/* Configuracion de TU proyecto Firebase.

   No se guarda en el codigo: la pegas una sola vez desde el propio panel
   ("Configurar proyecto", en la pantalla de entrada) y se queda guardada en
   este navegador. Asi el panel se puede publicar en cualquier sitio sin que
   tus datos viajen dentro del archivo. */

const CLAVE = "guardian_fb_config";

/** Saca apiKey, databaseURL, etc. del texto que copias de la consola de Firebase. */
export function leerConfigDeTexto(texto) {
  // Tolerante a proposito: con comillas dobles, simples, o sin comillas.
  const campo = (nombre) => {
    const re = new RegExp(
      "[\"']?" + nombre + "[\"']?\\s*:\\s*" +
      "(?:[\"']([^\"']+)[\"']|([^,\\n\\r}]+))"
    );
    const m = texto.match(re);
    if (!m) return "";
    if (m[1]) return m[1].trim();
    return (m[2] || "").trim().replace(/[,;]+$/, "");
  };

  const cfg = {
    apiKey: campo("apiKey"),
    authDomain: campo("authDomain"),
    databaseURL: campo("databaseURL") || campo("databaseUrl"),
    projectId: campo("projectId"),
    storageBucket: campo("storageBucket"),
    messagingSenderId: campo("messagingSenderId"),
    appId: campo("appId")
  };

  // Los dos que Firebase a veces no incluye, pero se deducen del projectId
  if (!cfg.databaseURL && cfg.projectId) {
    cfg.databaseURL = "https://" + cfg.projectId + "-default-rtdb.firebaseio.com";
  }
  if (!cfg.authDomain && cfg.projectId) {
    cfg.authDomain = cfg.projectId + ".firebaseapp.com";
  }

  if (!cfg.apiKey || !cfg.appId || !cfg.databaseURL) return null;
  return cfg;
}

export function guardarConfig(cfg) {
  localStorage.setItem(CLAVE, JSON.stringify(cfg));
}

function cargada() {
  try {
    const t = localStorage.getItem(CLAVE);
    return t ? JSON.parse(t) : null;
  } catch (e) {
    return null;
  }
}

const guardada = cargada();

/** true cuando ya hay un proyecto configurado en este navegador. */
export const hayConfig = guardada !== null;

/* Si todavia no hay nada, van valores vacios: el panel arranca igual y
   muestra el formulario de configuracion en vez de un error en blanco. */
export const firebaseConfig = guardada || {
  apiKey: "",
  authDomain: "",
  databaseURL: "https://sin-configurar.firebaseio.com",
  projectId: "",
  storageBucket: "",
  messagingSenderId: "",
  appId: ""
};
