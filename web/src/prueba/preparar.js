import '@testing-library/jest-dom/vitest'

// jsdom no implementa el desplazamiento de la ventana y avisa en cada llamada; quien lo comprueba lo espía.
if (typeof window !== 'undefined') window.scrollTo = () => {}
