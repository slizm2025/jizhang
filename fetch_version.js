const https = require('https');

https.get('https://api.bill.youqian.pro/version-control-server/user/version-control/officialVersion', (res) => {
  let data = '';
  res.on('data', (chunk) => { data += chunk; });
  res.on('end', () => {
    const obj = JSON.parse(data);
    console.log(JSON.stringify(obj, null, 2));
  });
});
