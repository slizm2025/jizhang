const fs = require('fs');
const decoded = fs.readFileSync('decoded_main.js', 'utf8');

// Find all routes or page definitions in the website
// Searching for Route path="..."
const routes = decoded.match(/path:\s*["'][^"']+["']/g) || decoded.match(/path="[^"]+"/g) || [];
console.log('Routes found:', routes);

// Let's also look for images or screenshots mentioned in the JS
const images = decoded.match(/static\/media\/[^"']+/g) || [];
console.log('Images found:', images);

// Look for download links
const links = decoded.match(/https?:\/\/[^\s"']+/g) || [];
console.log('Links found:');
const uniqueLinks = Array.from(new Set(links));
uniqueLinks.forEach(l => console.log(' - ', l));
