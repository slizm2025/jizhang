const fs = require('fs');

// Read roadmap.json as buffer and decode properly
const rawBuf = fs.readFileSync('roadmap.json');
console.log('Hex head:', rawBuf.subarray(0, 50).toString('hex'));

// If it's UTF-8, let's see why it showed mojibake or if it's already utf-8
// Let's decode utf-8
const str = rawBuf.toString('utf8');
console.log('Direct UTF-8:', str.substring(0, 300));

fs.writeFileSync('roadmap_utf8.json', JSON.stringify(JSON.parse(str), null, 2), 'utf8');
console.log('Saved roadmap_utf8.json');
