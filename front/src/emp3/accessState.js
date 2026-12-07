// Canonical metadata only: comparing equal authorization must not replace live UI state.
function canonical(value){
 if(Array.isArray(value))return value.map(canonical);
 if(value&&typeof value==='object')return Object.fromEntries(Object.keys(value).sort().map(key=>[key,canonical(value[key])]));
 return value;
}
export function accessStamp(context){
 return JSON.stringify(canonical({...context,capabilities:[...(context?.capabilities??[])].sort()}));
}
