const fs = require('fs');
const decoded = fs.readFileSync('decoded_main.js', 'utf8');

// Let's find version planning V1 / V2 details
const v1Index = decoded.indexOf('版本规划-V1');
const v2Index = decoded.indexOf('版本规划-V2');
console.log('V1 index:', v1Index, 'V2 index:', v2Index);

if (v1Index !== -1) {
  console.log('--- V1 context ---');
  console.log(decoded.substring(v1Index - 200, v1Index + 1500));
}

if (v2Index !== -1) {
  console.log('--- V2 context ---');
  console.log(decoded.substring(v2Index - 200, v2Index + 1500));
}
