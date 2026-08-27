const fs = require('fs');
const decoded = fs.readFileSync('decoded_main.js', 'utf8');

// Find all occurrences of document guides or text blocks
// Let's search for "新手引导", "账单报销", "内部转账", "预算", "导入", "导出"
const terms = ['新手引导', '账单报销', '内部转账', '多账本', '预算', '导入帮助', '支付宝', '微信', '网易有钱'];

terms.forEach(term => {
  let idx = 0;
  while ((idx = decoded.indexOf(term, idx)) !== -1) {
    console.log(`--- Term: ${term} at index ${idx} ---`);
    console.log(decoded.substring(Math.max(0, idx - 100), Math.min(decoded.length, idx + 400)));
    idx += term.length;
  }
});
