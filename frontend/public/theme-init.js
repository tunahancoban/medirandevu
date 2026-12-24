// Runs before the page is drawn (a blocking <script> in index.html), so a dark-theme user never
// sees a white flash. An external file because the production CSP forbids inline scripts.
// Same rule as src/utils/theme.js: a stored choice, otherwise the system setting.
;(function () {
  var theme = null
  try {
    theme = localStorage.getItem('theme')
  } catch (e) {
    /* storage blocked */
  }
  if (theme !== 'dark' && theme !== 'light') {
    theme = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
  }
  document.documentElement.setAttribute('data-theme', theme)
})()
