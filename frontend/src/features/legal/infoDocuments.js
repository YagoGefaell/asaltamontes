// Informative texts that are not part of what an account accepts: they carry no version and changing them does not
// raise TERMS_VERSION. Shown by the same page as the legal texts (/legal/:doc).

/** slug -> document, like LEGAL_DOCUMENTS. `draft`: the text still waits for the direction of the association. */
export const INFO_DOCUMENTS = {
  // T76 (D-061.5): the criteria are written by the direction; until then, what the app does
  coordinadoras: {
    slug: "coordinadoras",
    title: "Cómo se designan las coordinadoras",
    summary: "Las comunidades verificadas las llevan capitanas que designa la dirección de Asaltamontes Female.",
    draft: "BORRADOR — pendiente del texto de la dirección.",
    sections: [
      {
        title: "Quién es coordinadora",
        paragraphs: [
          "Las capitanas (la propietaria y las moderadoras) de una comunidad verificada. La dirección de la asociación las designa y las retira.",
          "La propietaria también puede nombrar moderadoras; la dirección ve esos cambios.",
        ],
      },
      {
        title: "Quién es la propietaria",
        paragraphs: [
          "La cuenta de la asociación o una coordinadora designada por la dirección.",
          "Si la propiedad cambia de manos sin pasar por la dirección, la comunidad pierde el sello de verificada.",
        ],
      },
    ],
  },
};
