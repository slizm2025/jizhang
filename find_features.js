const fs = require('fs');
const decoded = fs.readFileSync('decoded_main.js', 'utf8');

// Let's find version logs or detailed feature descriptions in the bundle
// Look for strings mentioning versions, components, features
const lines = [];
const matchAll = decoded.match(/["'`]([^"'`]*?(?:小青账|记账|版本|资产|账本|报销|转账|预算|小组件|导入|导出|退款|借贷|分期|利息|标签|汇率|币种|退款|报表|日历|折线图|饼图|柱状图|桌面|快捷|卡片|模板|周期|分摊|结余|周期记账|自动记账|多币种)[^"'`]*?)["'`]/g) || [];

console.log('Total matched segments:', matchAll.length);
const unique = Array.from(new Set(matchAll.map(s => s.slice(1, -1).trim()))).filter(s => s.length > 2);
fs.writeFileSync('feature_strings.txt', unique.join('\n'), 'utf8');
console.log('Saved feature strings:', unique.length);
