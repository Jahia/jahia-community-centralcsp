import {useMutation, useQuery} from '@apollo/client';
import {GET_CENTRALCSP_SETTINGS, UPDATE_CENTRALCSP_SETTINGS} from '../gql/queries';

/**
 * Wraps the read-and-write of a site's CentralCSP settings.
 * Cache strategy: refetchQueries after a mutation (matches securitytxt) -
 * simple, correct, no manual writeQuery gymnastics for fields that depend
 * on server-side computation (effectiveRecipients, masks, validation status).
 */
export function useCentralCspSettings(siteKey) {
    const {data, loading, error, refetch} = useQuery(GET_CENTRALCSP_SETTINGS, {
        variables: {siteKey},
        fetchPolicy: 'network-only'
    });

    const [updateMutation, {loading: saving}] = useMutation(UPDATE_CENTRALCSP_SETTINGS, {
        refetchQueries: [{query: GET_CENTRALCSP_SETTINGS, variables: {siteKey}}],
        awaitRefetchQueries: true
    });

    const settings = (data && data.centralCspSettings) || null;

    const update = variables => updateMutation({variables: {siteKey, ...variables}});

    return {settings, loading, error, saving, update, refetch};
}

export default useCentralCspSettings;
