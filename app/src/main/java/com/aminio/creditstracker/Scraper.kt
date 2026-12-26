package com.aminio.creditstracker

/**
 * JavaScript injected into the logged-in usage page to read the rendered credits data.
 *
 * IMPORTANT: the live page is a CSS-grid "table", NOT an HTML <table>. Each history row is a
 * `div[class*="grid-cols-"][class*="minmax"]` containing:
 *   - a `span[class*="text-right"]`  -> the credit change (e.g. "-4.49", "+500.00")
 *   - a `span[title]` with a date    -> the time ("2026-12-26 10:32")
 *   - a `span[title]` without a date -> the source ("Desktop")
 *   - the details text               -> the main block span
 * We read these from DOM attributes / structure so it works regardless of which responsive column
 * layout the phone is currently rendering (the mobile layout hides some spans via CSS, but they
 * still exist in the DOM, so attribute-based extraction is robust to DPI / width changes).
 *
 * Results are posted once through the "QWBridge" interface. console.log lines are forwarded to
 * logcat (tag QWScraper) to help diagnose extraction failures.
 */
object Scraper {

    const val JS = """
(function () {
  var MAX_PAGES = 12;
  function log(m){ try{ console.log('[QW] '+m); }catch(e){} }
  function sleep(ms){ return new Promise(function(res){ setTimeout(res, ms); }); }
  function txt(){ return (document.body && document.body.innerText) || ''; }
  function visible(e){ return e && e.offsetParent !== null; }

  function findControl(label){
    var els = document.querySelectorAll('button,[role=tab],a,div,span,li');
    for (var i=0;i<els.length;i++){ var e=els[i]; if(!visible(e)) continue;
      if(((e.innerText||'').trim())===label) return e; }
    return null;
  }

  function findNext(){
    var els = document.querySelectorAll('button,a,[role=button]');
    for (var i=0;i<els.length;i++){ var e=els[i]; if(!visible(e)) continue;
      var t=((e.innerText||'')+' '+(e.getAttribute('aria-label')||'')).trim().toLowerCase();
      if(t.indexOf('next')!==-1){ if(e.disabled||e.getAttribute('aria-disabled')==='true') return null; return e; } }
    return null;
  }

  function isNumeric(s){ return /^[-+]?[\d.,]+$/.test((s||'').replace(/\s+/g,'')); }
  function num(s){ var v=parseFloat(String(s||'').replace(/[^\d.\-]/g,'')); return isNaN(v)?0:v; }

  function scrapeRows(){
    var rows=[];
    var grids=document.querySelectorAll('div[class*="grid-cols-"][class*="minmax"]');
    for (var i=0;i<grids.length;i++){
      var g=grids[i];
      var changeEl=g.querySelector('span[class*="text-right"]');
      if(!changeEl) continue;
      var ctext=(changeEl.innerText||'').trim();
      if(!isNumeric(ctext)) continue; // skip the column header
      var spans=g.querySelectorAll('span');
      var time='', source='';
      for (var j=0;j<spans.length;j++){
        var tt=spans[j].getAttribute('title')||'';
        if(/^\d{4}-\d{2}-\d{2}/.test(tt)){ if(!time) time=tt; }
        else if(tt && !/^\d{4}-\d{2}-\d{2}/.test(tt)){ if(!source) source=tt; }
      }
      if(!time){ for (var j=0;j<spans.length;j++){ var it=(spans[j].innerText||'').trim();
        if(/\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}/.test(it)){ time=it; break; } } }
      var details='';
      var dEl=g.querySelector('span[class*="text-14"]');
      if(dEl) details=(dEl.innerText||'').trim();
      if(!details){ var best='';
        for (var j=0;j<spans.length;j++){ var it=(spans[j].innerText||'').trim();
          if(it && it!==time && it!==source && it!==ctext && it.length>best.length && !/^\d{4}-\d{2}-\d{2}/.test(it)) best=it; }
        details=best; }
      rows.push({ time:time, source:source, details:details, change:ctext });
    }
    return rows;
  }

  function rowKey(r){ return (r.time+'|'+r.source+'|'+r.details+'|'+r.change).replace(/\s+/g,' '); }

  async function collectTab(label){
    var tab=findControl(label);
    if(tab){ tab.click(); await sleep(1500); }
    var all=[], seen={}, prevFirst=null;
    for (var page=0;page<MAX_PAGES;page++){
      var rows=scrapeRows(), added=0;
      for (var i=0;i<rows.length;i++){ var k=rowKey(rows[i]); if(!seen[k]){ seen[k]=1; all.push(rows[i]); added++; } }
      log('page '+page+' tab='+label+' raw='+rows.length+' new='+added);
      var next=findNext();
      if(!next) break;
      var before=(all.length?rowKey(all[all.length-1]):'');
      next.click(); await sleep(1500);
      var after=scrapeRows();
      if(after.length && rowKey(after[0])===before && added===0) break;
    }
    return all;
  }

  function scrapeMeta(){
    var t=txt();
    // Flexible: "Available" followed by any gap (newline OR spaces) then the number.
    var avail=(t.match(/Available[^0-9]*([\d][\d.,]*)/i)||[])[1]||'';
    var plan=((t.match(/Plan:\s*([^\n]+)/)||[])[1]||'').trim();
    var user=(t.split('\n')[0]||'').trim();
    var buckets=[];
    // Primary: DOM structure. Buckets are <li> with <p>name</p><p>Valid: from to to</p><p>N remaining</p>.
    var lis=document.querySelectorAll('ul li');
    for (var i=0;i<lis.length;i++){
      var ps=lis[i].querySelectorAll('p');
      if(ps.length<2) continue;
      var name=(ps[0].innerText||'').trim();
      var validLine=(ps[1].innerText||'').trim();
      var rem=(ps[ps.length-1].innerText||'').trim();
      if(/Valid:/i.test(validLine) && /remaining/i.test(rem)){
        var vm=validLine.replace(/^Valid:\s*/i,'');
        var parts=vm.split(/\s+to\s+/i);
        buckets.push({name:name, validFrom:(parts[0]||'').trim(), validTo:(parts[1]||'').trim(), remaining:rem});
      }
    }
    // Fallback: text regex if DOM path found nothing.
    if(buckets.length===0){
      var re=/([^\n]+)\nValid:\s*([^\n]+?)\s+to\s+([^\n]+)\n([\d.,]+)\s+remaining/g;
      var m; while((m=re.exec(t))){ buckets.push({name:m[1].trim(),validFrom:m[2].trim(),validTo:m[3].trim(),remaining:m[4]}); }
    }
    // On the real page, the top "Available" figure equals the sum of every active bucket's
    // remaining amount (verified against the reference snapshot: 29.38 + 500.00 = 529.38). The
    // bucket list is the most reliable source, so prefer it; fall back to the label regex only when
    // no buckets were captured. This also prevents a mis-parse from ever showing 0.
    var bucketSum=0; for(var i=0;i<buckets.length;i++){ bucketSum+=num(buckets[i].remaining); }
    if(bucketSum>0){ var by=String(Math.round(bucketSum*100)/100); if(by!==avail) log('avail '+avail+' -> bucketSum '+by); avail=by; }
    else if(num(avail)<=0){ avail=''; }
    return {available:avail, plan:plan, user:user, buckets:buckets};
  }

  function isReady(){
    var t=txt();
    return /Credit history|My credits/i.test(t) &&
      document.querySelectorAll('div[class*="grid-cols-"][class*="minmax"] span[class*="text-right"]').length>0;
  }

  function send(p){ try{ QWBridge.onCredits(JSON.stringify(p)); }catch(e){ log('send err '+e); } }

  (async function(){
    try{
      if(!isReady()){ log('not ready'); send({ready:false}); return; }
      var meta=scrapeMeta();
      var used=await collectTab('Used');
      var received=await collectTab('Received');
      // The summary/buckets panel can render late or be reflowed by tab clicks; re-read and keep
      // whichever pass produced the most complete data so a transient empty read never wins.
      var meta2=scrapeMeta();
      if(!meta.available && meta2.available) meta.available=meta2.available;
      if(meta.buckets.length<meta2.buckets.length) meta.buckets=meta2.buckets;
      if(!meta.plan && meta2.plan) meta.plan=meta2.plan;
      log('DONE avail='+meta.available+' used='+used.length+' received='+received.length+' buckets='+meta.buckets.length);
      send({ready:true, available:meta.available, plan:meta.plan, user:meta.user, buckets:meta.buckets, used:used, received:received});
    }catch(e){ log('fatal '+e); send({ready:false}); }
  })();
})();
"""
}
