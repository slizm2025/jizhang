const https = require('https');

function searchGithub(query) {
  const options = {
    hostname: 'api.github.com',
    path: '/search/repositories?q=' + encodeURIComponent(query) + '&sort=stars&order=desc&per_page=6',
    headers: {
      'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)'
    }
  };
  return new Promise((resolve) => {
    https.get(options, (res) => {
      let data = '';
      res.on('data', chunk => data += chunk);
      res.on('end', () => {
        try {
          resolve(JSON.parse(data));
        } catch(e) {
          resolve({ error: e.message });
        }
      });
    }).on('error', (err) => resolve({ error: err.message }));
  });
}

async function run() {
  const queries = [
    'money-manager android in:description,name,topics language:kotlin',
    'expense-tracker android in:description,name,topics language:kotlin',
    'ledger android in:description,name,topics language:kotlin',
    '记账 in:description,name,topics language:kotlin',
    'jetpack-compose money in:description,name,topics language:kotlin'
  ];

  for (const q of queries) {
    console.log(`=== Query: ${q} ===`);
    const res = await searchGithub(q);
    if (res.items) {
      for (const item of res.items) {
        console.log(`- [${item.full_name}] (${item.stargazers_count} stars)`);
        console.log(`  Desc: ${item.description}`);
        console.log(`  URL: ${item.html_url}`);
      }
    } else {
      console.log('No items or error:', res.message || res.error);
    }
    console.log();
  }
}

run();
