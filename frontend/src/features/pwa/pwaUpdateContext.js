import { createContext } from 'react'

// Cada cuánto se busca un sw.js nuevo en una pestaña abierta (y al volver a primer plano)
export const UPDATE_CHECK_MS = 60 * 60 * 1000

export const PwaUpdateContext = createContext(null)
