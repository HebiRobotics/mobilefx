// The bundled pages check's script: logs the origin, whether style.css applied, data.json and a missing file's status
console.log('origin ' + location.origin + ' secure ' + window.isSecureContext);
window.addEventListener('load', () => {
    const weight = getComputedStyle(document.getElementById('styled')).fontWeight;
    console.log('style ' + (weight === '700' ? 'applied' : 'missing ' + weight));
    fetch('data.json').then(response => response.json())
        .then(data => console.log('data ' + data.message), error => console.error('data failed ' + error));
    fetch('missing.json').then(response => console.log('missing ' + response.status),
        error => console.error('missing failed ' + error));
});
