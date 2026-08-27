const fs = require('fs');
const decoded = fs.readFileSync('decoded_main.js', 'utf8');

// Find all string literals (enclosed in double quotes or single quotes or backticks) that have length > 10 and contain Chinese
const matches = decoded.match(/"([^"]*?[\u4e00-\u9fa5]+[^"]*?)"/g) || [];
console.log('Matches count:', matches.length);

const cleaned = matches.map(s => s.slice(1, -1)).filter(s => s.length > 3);
console.log('Long strings count:', cleaned.length);

fs.writeFileSync('extracted_strings.txt', cleaned.join('\n'), 'utf8');
console.log('Written to extracted_strings.txt');
