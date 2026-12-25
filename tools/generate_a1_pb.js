const fs=require('fs'), crypto=require('crypto'), path=require('path');
const vi=n=>{const a=[]; do{let b=n&127;n=Math.floor(n/128);a.push(b|(n?128:0))}while(n);return Buffer.from(a)};
const text=(t,s)=>{const b=Buffer.from(s);return Buffer.concat([vi(t*8+2),vi(b.length),b])};
const integer=(t,n)=>Buffer.concat([vi(t*8),vi(n)]);
const msg=(t,b)=>Buffer.concat([vi(t*8+2),vi(b.length),b]);
const apn=f=>msg(2,Buffer.concat(f));
const cb=(k,v)=>msg(2,Buffer.concat([text(1,k),integer(5,v?1:0)]));
const ci=(k,v)=>msg(2,Buffer.concat([text(1,k),integer(3,v)]));
const ct=(k,v)=>msg(2,Buffer.concat([text(1,k),text(2,v)]));
const ca=(k,v)=>msg(2,Buffer.concat([text(1,k),msg(7,Buffer.concat(v.map(x=>integer(1,x))))]));
const apns=msg(3,Buffer.concat([
 apn([text(1,'A1 BY Internet'),text(2,'internet'),integer(3,1),integer(3,3),integer(10,1),integer(14,2),integer(15,2),integer(24,0)]),
 apn([text(1,'A1 BY MMS'),text(2,'mms'),integer(3,2),integer(10,1),text(11,'http://mmsc'),integer(14,2),integer(15,2),integer(24,0)]),
 apn([text(1,'A1 BY IMS'),text(2,'ims'),integer(3,7),text(4,'14|18|20'),integer(14,2),integer(15,2),integer(23,0)]),
 apn([text(1,'A1 BY XCAP'),text(2,'xcap'),integer(3,11),integer(14,2),integer(15,2),integer(23,0)])]));
const configs=Buffer.concat([
ct('iwlan.epdg_static_address_string','epdg.epc.mnc001.mcc257.pub.3gppnetwork.org'),ca('iwlan.epdg_address_priority_int_array',[0,1]),cb('carrier_default_wfc_ims_enabled_bool',false),ct('default_vm_number_string','+375296000200'),cb('vendor.ims.carrier_video_over_lte_bool',false),ct('bsf.bsf_server_fqdn_string','bsf.ims.mnc001.mcc257.pub.3gppnetwork.org'),ci('bsf.bsf_server_port_int',8080),ct('xcap_apn_name_string','xcap'),ct('imsss.ut_as_server_fqdn_string','xcap.ims.mnc001.mcc257.pub.3gppnetwork.org'),cb('carrier_vt_available_bool',false),cb('carrier_volte_available_bool',true),cb('editable_enhanced_4g_lte_bool',true),cb('hide_enhanced_4g_lte_bool',false),cb('enhanced_4g_lte_on_by_default_bool',true),cb('carrier_wfc_ims_available_bool',true),cb('carrier_supports_ss_over_ut_bool',true),cb('show_4g_for_lte_data_icon_bool',true),ci('carrier_ussd_method_int',1),cb('hide_lte_plus_data_icon_bool',false)]);
const data=Buffer.concat([text(1,'a1_by'),integer(2,16),apns,msg(4,configs)]),root=path.resolve(__dirname,'..');
for(const p of ['profiles/a1_by.pb','app/src/main/assets/a1_by.pb'])fs.writeFileSync(path.join(root,p),data);
console.log(data.length,crypto.createHash('sha256').update(data).digest('hex'));
