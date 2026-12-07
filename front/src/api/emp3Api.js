import axios from 'axios';
const base=dataset=>`/api/emp3/${encodeURIComponent(dataset)}`;
export const context=(dataset,params,signal)=>axios.get(`${base(dataset)}/context`,{params,signal});
export const chart=(dataset,asOf,signal)=>axios.get(`${base(dataset)}/chart`,{params:{asOf},signal});
export const records=(dataset,resource,params,signal)=>axios.get(`${base(dataset)}/records/${encodeURIComponent(resource)}`,{params,signal});
export const append=(dataset,resource,params,body)=>axios.post(`${base(dataset)}/records/${encodeURIComponent(resource)}`,body,{params});
export const action=(dataset,path,body,params)=>axios.post(`${base(dataset)}/${path}`,body,{params});

export const analysis=(dataset,params,signal)=>axios.get(`${base(dataset)}/analysis`,{params,signal});
export const economics=(dataset,employee,params,signal)=>axios.get(`${base(dataset)}/employees/${encodeURIComponent(employee)}/economics`,{params,signal});

export const detail=(dataset,resource,id,params,signal)=>axios.get(`${base(dataset)}/details/${encodeURIComponent(resource)}/${encodeURIComponent(id)}`,{params,signal});
export const observations=(dataset,params,signal)=>axios.get(`${base(dataset)}/observation-summary`,{params,signal});
export const manpower=(dataset,params,signal)=>axios.get(`${base(dataset)}/manpower`,{params,signal});
export const contributionTrace=(dataset,employee,params,signal)=>axios.get(`${base(dataset)}/employees/${encodeURIComponent(employee)}/contribution-trace`,{params,signal});
export const sensitivity=(dataset,body,signal)=>axios.post(`${base(dataset)}/sensitivity`,body,{signal});
