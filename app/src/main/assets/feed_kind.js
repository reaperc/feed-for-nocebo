// What kind of page did Google send? Only for Copy Diagnostics and for how long to leave Google alone.
// Our own words and counts, and nothing that the page says.
(() => {
  const S = window.__feedShared;
  if (location.pathname.startsWith('/sorry')) return 'check';
  if (/^consent\./.test(location.hostname)) return 'consent';
  const found = S.findList();
  const stories = found.feedList ? S.storiesIn(found.feedList).filter(b => S.linkIn(b)).length : 0;
  if (stories > 1) return 'stories ' + stories;
  const counts = ` marks=${document.querySelectorAll('[data-tweed-card]').length} pictures=${Array.from(document.images).filter(i => i.getBoundingClientRect().width > 150).length}`;
  if (document.readyState !== 'complete') return 'still loading' + counts;
  if (document.querySelector('form[action*="consent."]')) return 'consent' + counts;
  const has = q => !!document.querySelector(q);
  const inside = has('a[href*="SignOutOptions"], a[href*="/Logout"]'), outside = has('a[href*="ServiceLogin"], a[href*="accounts.google.com/signin"]');
  return (outside && !inside ? 'signed out' : 'no stories') + (inside ? ' signed in' : '') + counts;
})();
