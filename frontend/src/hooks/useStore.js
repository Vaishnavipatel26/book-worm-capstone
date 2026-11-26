import { useContext } from 'react'
import { StoreContext } from '../context/contexts'

export default function useStore() {
  return useContext(StoreContext)
}
