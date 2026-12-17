// Legal texts of the app (T25c). THEY ARE A DRAFT written by the development team, not legal advice:
// they must be reviewed by Yago or a lawyer before the first invitation (see docs/ai/tasks/T25-invites-legal.md, Q7).
//
// Versioning: TERMS_VERSION is what a new account accepts and what the backend stores in users.terms_version.
// It must equal `asaltamontes.legal.terms-version` in backend/src/main/resources/application.properties.
// Whenever ANY text below changes, raise TERMS_VERSION and UPDATED_AT here and in the backend, in the same PR.

export const TERMS_VERSION = "2026-12-17";
export const UPDATED_AT = "17 de diciembre de 2026";

// Data controller: the association that runs the app (D-028). Yago develops and hosts it on its behalf (data processor).
export const CONTACT_EMAIL = "asaltamontesfemaleclub@gmail.com";
export const MIN_AGE = 16;

const CONTROLLER =
  "Asaltamontes Female, asociación sin ánimo de lucro con CIF G13821590 y domicilio en C/ Combro 11 bajo, " +
  `Coruxo, 36331 Vigo (Pontevedra). Contacto: ${CONTACT_EMAIL}.`;

/** slug -> document. Each section: { title, paragraphs?: string[], items?: string[] } */
export const LEGAL_DOCUMENTS = {
  terminos: {
    slug: "terminos",
    title: "Términos de uso",
    summary: "Qué puedes esperar de Asaltamontes Female y qué esperamos de ti.",
    sections: [
      {
        title: "Qué es esto",
        paragraphs: [
          "Asaltamontes Female es la red social de la asociación del mismo nombre, para mujeres que corren y hacen deporte de montaña: perfiles, publicaciones, comunidades, quedadas y mensajes.",
          "Ahora mismo es una demo privada, solo con invitación. Puede cambiar, tener fallos o borrarse por completo: no la uses como única copia de nada que te importe.",
        ],
      },
      {
        title: "Tu cuenta",
        items: [
          `Tienes que tener al menos ${MIN_AGE} años. No comprobamos la edad, pero al registrarte nos aseguras que la tienes.`,
          "Los datos que das tienen que ser ciertos. Una persona, una cuenta.",
          "Eres responsable de tu contraseña y de lo que se haga con tu cuenta. Si crees que alguien entra sin permiso, cambia la contraseña y cierra las sesiones en Ajustes → Seguridad.",
          "Puedes borrar tu cuenta cuando quieras desde Ajustes → Seguridad.",
        ],
      },
      {
        title: "Lo que publicas",
        items: [
          "Lo que subes es tuyo. Nos das permiso para guardarlo y mostrarlo dentro de la app a las personas que tú elijas con la privacidad de tu perfil y de cada comunidad.",
          "Solo publica lo que puedas compartir: fotos propias o con permiso de quien sale en ellas.",
          "Tienes que cumplir las Normas de la comunidad. Si no, podemos quitar contenido o suspender la cuenta.",
        ],
      },
      {
        title: "Quedadas y montaña",
        paragraphs: [
          "La app solo pone en contacto a personas: no organiza, supervisa ni asegura las quedadas. Correr por montaña tiene riesgos. Cada persona decide si va y es responsable de su seguridad, su equipo y su preparación. Nadie de la app te acompaña ni te garantiza nada sobre el recorrido o las demás participantes.",
        ],
      },
      {
        title: "Moderación",
        paragraphs: [
          "Cualquier usuaria puede denunciar contenido o personas. El equipo de moderación revisa las denuncias y puede ocultar contenido, suspender una cuenta unos días o expulsarla. Si crees que ha sido un error, escríbenos.",
        ],
      },
      {
        title: "Responsabilidad",
        paragraphs: [
          "Hacemos lo posible por que el servicio funcione y sea seguro, pero se ofrece tal cual, sin garantías de que esté siempre disponible. No somos responsables de lo que publiquen otras personas ni de lo que ocurra en una quedada, salvo lo que la ley no permita excluir.",
        ],
      },
      {
        title: "Cambios y ley aplicable",
        paragraphs: [
          "Si cambiamos estos términos, subiremos su versión y te avisaremos. Se aplica la ley española.",
          `Responsable del servicio: ${CONTROLLER}`,
        ],
      },
    ],
  },

  privacidad: {
    slug: "privacidad",
    title: "Política de privacidad",
    summary: "Qué datos guardamos, para qué y cómo ejercer tus derechos.",
    sections: [
      {
        title: "Quién es responsable",
        paragraphs: [
          CONTROLLER,
          "La app la desarrolla y la aloja Yago Gefaell por encargo de la asociación, en un servidor de Hetzner situado en la Unión Europea. Solo trata tus datos para prestar este servicio y siguiendo las instrucciones de la asociación.",
        ],
      },
      {
        title: "Qué datos tratamos y para qué",
        items: [
          "Cuenta: email, nombre de usuaria y contraseña (guardada cifrada, nunca en claro). Con Google, el email, nombre y foto que Google nos envía. Para que puedas entrar y usar la app.",
          "Perfil: nombre, foto, biografía, nivel de carrera y, si los rellenas, fecha de nacimiento y teléfono. Para mostrar tu perfil según la privacidad que elijas.",
          "Tu zona: la ciudad que indiques y su centro aproximado (redondeado a un kilómetro, nunca tu posición exacta). Es privada: nadie más la ve. Solo la usamos para sugerirte quedadas, personas y comunidades cercanas. Si quieres contar de dónde eres, puedes ponerlo en tu biografía.",
          "Contenido: publicaciones, comentarios, «me gusta», imágenes, a quién sigues, comunidades y bloqueos. Para el funcionamiento de la red social.",
          "Quedadas: el punto de encuentro (lugar y coordenadas) que escribe la organizadora y quién se apunta. Solo usamos tu ubicación del dispositivo si pulsas «Usar mi ubicación» y aceptas el permiso del navegador.",
          "Mensajes: chats privados, de grupo y de quedada.",
          "Notificaciones: si las activas, guardamos la suscripción de cada dispositivo (una dirección técnica que da el navegador y el tipo de dispositivo) para mandarte notificaciones de mensajes y actividad. Se borra al cerrar sesión, al desactivarlas o al borrar la cuenta.",
          "Seguridad y moderación: denuncias, registro de acciones de moderación, fecha de último acceso, sesiones abiertas y registros técnicos del servidor (dirección IP, fecha y ruta pedida) que se rotan y se borran con el tiempo.",
          "Uso de la app: apuntamos algunas acciones (publicar, ver o compartir una quedada, apuntarte o cambiar tu respuesta, abrir su enlace, unirte a una comunidad y denunciar), con la fecha y la pantalla desde la que lo haces. Sin guardar tu IP ni tu navegador, y sin nada de lo que escribes. Es medición propia: no sale de nuestro servidor. Solo la administración ve las cifras de conjunto, para saber si las quedadas funcionan.",
          "Funcionamiento del servicio: con la fecha de tu último día de uso calculamos cifras de conjunto (por ejemplo, cuántas usuarias han entrado esta semana) para saber cómo va la app. Solo la administración las ve, nunca se usan para publicidad ni para hacer perfiles.",
          "Aceptación de estos textos: versión que aceptaste y fecha.",
        ],
      },
      {
        title: "Base legal",
        items: [
          "Ejecución del servicio que pides al crear la cuenta (cuenta, perfil, publicaciones, mensajes).",
          "Tu consentimiento para lo opcional (foto, teléfono, fecha de nacimiento, ubicación del dispositivo). Puedes retirarlo cuando quieras.",
          "Tu consentimiento para las notificaciones: es el permiso del navegador, que retiras desde Ajustes o desde el propio navegador.",
          "Interés legítimo en la seguridad, la moderación y el buen funcionamiento del servicio (denuncias, límites de uso, registros técnicos y cifras de uso de conjunto).",
        ],
      },
      {
        title: "Con quién se comparte",
        paragraphs: [
          "No vendemos datos ni hay publicidad ni analítica de terceros. Lo que se comparte, para que la app funcione:",
        ],
        items: [
          "Otras usuarias: lo que publicas, según la privacidad de tu perfil y de cada comunidad.",
          "Quien tenga el enlace de una quedada, aunque no tenga cuenta: su título, fecha, ciudad, distancia, nivel y cuántas van. Nunca el punto exacto, ni caras ni nombres de quien va. Solo se nombra a quien organiza si es una comunidad oficial.",
          "Google (inicio de sesión con Google y el enlace «Cómo llegar» de Google Maps, que solo se abre si lo pulsas): reciben tu dirección IP y los datos propios de cada servicio.",
          "OpenStreetMap (mapas) y Photon de Komoot (buscador de lugares): reciben tu IP, la zona del mapa que ves y el texto del lugar que buscas. Si pulsas «Usar mi ubicación», Photon recibe tu posición redondeada a un kilómetro para saber en qué ciudad estás; a nosotras solo nos llega la ciudad y su centro.",
          "ui-avatars.com: si no tienes foto, dibuja tu avatar y recibe la inicial de tu nombre y tu IP.",
          "El servicio de notificaciones de tu navegador (Google para Chrome y Android, Apple para Safari e iPhone, Mozilla para Firefox): recibe la notificación (remitente y, si no lo ocultas en Ajustes, el principio del mensaje) para entregarlo en tu dispositivo.",
          "Resend (envío de correos de verificación y avisos): recibe tu email y el contenido del correo, solo cuando el envío de correo está activado.",
          "Hetzner Online GmbH (Alemania), el proveedor del servidor donde se aloja la app y de su espacio de copias de seguridad (Storage Box). Actúa como encargado del tratamiento, dentro de la Unión Europea. Las copias externas se guardan cifradas: Hetzner no puede leer su contenido.",
          "Sentry (aviso de errores del servidor, servicio en la región de la Unión Europea): recibe solo datos técnicos de los errores (tipo de error, pila de ejecución, versión y entorno), sin datos personales ni contenido. Antes de enviarlos se eliminan los mensajes, los emails, las cabeceras, las cookies y las direcciones; no se envía ningún dato que te identifique.",
          "Un servicio de disponibilidad: no está activado. Si se activa, se añadirá aquí antes.",
        ],
      },
      {
        title: "Cuánto tiempo",
        items: [
          "Mientras tengas la cuenta.",
          "Al pedir borrarla, hay 14 días de gracia con la cuenta oculta y desactivada; si entras de nuevo, se recupera. Pasado ese plazo se borra tu contenido y tus datos personales. Algunos mensajes o comentarios en conversaciones de otras personas pueden quedar sin tu nombre.",
          "Denuncias ya resueltas: se borran pasado un tiempo (30 días por defecto).",
          "Notificaciones: 90 días las leídas y 180 las no leídas.",
          "Acciones de uso de la app: 13 meses. Si borras la cuenta, las tuyas dejan de estar ligadas a ti y se guardan anónimas hasta cumplir ese plazo.",
          "Copias de seguridad: las del propio servidor, hasta 4 semanas; las copias externas cifradas (en la Storage Box de Hetzner) se conservan hasta 6 meses, así que tus datos pueden permanecer en ellas ese tiempo tras borrar la cuenta.",
        ],
      },
      {
        title: "Tus derechos",
        paragraphs: [
          "Puedes acceder a tus datos, corregirlos, borrarlos, limitar su uso, oponerte, retirar el consentimiento y llevártelos.",
        ],
        items: [
          "Descargar tus datos: Ajustes → Seguridad → Descargar mis datos.",
          "Borrar tu cuenta: Ajustes → Seguridad → Eliminar cuenta.",
          "Corregir el perfil: Ajustes → Perfil.",
          `Para lo demás, escribe a ${CONTACT_EMAIL}. Si no te contestamos bien, puedes reclamar ante la Agencia Española de Protección de Datos (aepd.es).`,
        ],
      },
      {
        title: "Edad mínima",
        paragraphs: [`La app es para mayores de ${MIN_AGE} años. Si sabes de una cuenta de una persona menor, avísanos y la borraremos.`],
      },
    ],
  },

  cookies: {
    slug: "cookies",
    title: "Cookies y almacenamiento",
    summary: "Solo usamos lo imprescindible para que la app funcione.",
    sections: [
      {
        title: "Qué usamos",
        paragraphs: [
          "Solo usamos cookies y almacenamiento técnicos, necesarios para el servicio que pides. Por eso no te pedimos consentimiento previo: no hay cookies de analítica, publicidad ni seguimiento.",
        ],
        items: [
          "Cookie «refreshToken»: mantiene tu sesión abierta. Es privada del navegador (HttpOnly, no la lee ningún script), caduca a los 7 días y se borra al cerrar sesión.",
          "Almacenamiento del navegador (localStorage): recuerda cosas de la interfaz, como que ya has leído el aviso de cookies y tus búsquedas recientes (solo en tu dispositivo).",
        ],
      },
      {
        title: "Servicios de terceros",
        paragraphs: [
          "Al cargar el mapa (OpenStreetMap) o el inicio de sesión de Google, esos servicios reciben tu dirección IP. La tipografía se sirve desde nuestro propio servidor. Más detalle en la política de privacidad.",
        ],
      },
      {
        title: "Cómo borrarlas",
        paragraphs: [
          "Cerrando sesión se elimina la cookie de sesión. También puedes borrar los datos del sitio desde los ajustes de tu navegador.",
        ],
      },
    ],
  },

  normas: {
    slug: "normas",
    title: "Normas de la comunidad",
    summary: "Para que sea un sitio seguro y agradable para todas.",
    sections: [
      {
        title: "Trata bien a las demás",
        items: [
          "Respeto siempre. Nada de insultos, acoso, amenazas ni humillaciones.",
          "Sin discriminación por cuerpo, edad, nivel, origen, orientación, religión o cualquier otra condición.",
          "Disentir está bien; atacar a una persona, no.",
        ],
      },
      {
        title: "Qué no se puede publicar",
        items: [
          "Contenido ilegal, violento, sexual o que incite al odio o a hacerse daño.",
          "Fotos o datos de otras personas (cara, teléfono, ubicación) sin su permiso.",
          "Spam, publicidad o venta sin permiso de la moderación, y cuentas falsas o que suplanten a otra persona.",
          "Colaboraciones pagadas: no se puede publicar contenido de una marca a cambio de dinero, producto o cualquier otra ventaja.",
        ],
      },
      {
        title: "Quedadas",
        items: [
          "Sé clara con el nivel, el recorrido y el punto de encuentro; avisa si cancelas.",
          "No compartas el lugar exacto de otra persona ni su casa.",
          "Valora tu seguridad: sal con equipo adecuado, avisa a alguien y no te sientas obligada a ir o continuar si algo no te encaja.",
        ],
      },
      {
        title: "Si algo va mal",
        paragraphs: [
          "Usa «Denunciar» en el menú ⋯ de la persona, la publicación, el comentario, la comunidad o la quedada. La moderación lo revisa. También puedes bloquear a cualquier usuaria.",
          "Según la gravedad, podemos ocultar contenido, suspender la cuenta unos días o expulsarla. Si crees que nos hemos equivocado, escríbenos.",
        ],
      },
    ],
  },
};

export const LEGAL_ORDER = ["terminos", "privacidad", "cookies", "normas"];
