import ProfileFollowButton from '../../features/users/components/ProfileFollowButton'

/**
 * Follow button of a person in a list (Inicio, Buscar, seguidoras, notificaciones). Same three states as the one of
 * the profile (BUG-102): «Seguir» (or «Pedir seguir» for a private profile), «Solicitado» while the request waits, and
 * «Siguiendo». In a list it is drawn in outline, so the rows do not compete with the action of the screen (T113). The server answer decides between following and requested, so it never shows «Siguiendo» for a
 * request. `followLabel` replaces «Seguir» for a public profile (e.g. «Seguir también»).
 */
export default function FollowUserButton({
  userId,
  initialIsFollowing = false,
  initialIsRequested = false,
  isPrivate = false,
  followLabel = 'Seguir',
  onToggle = null,
}) {
  return (
    <ProfileFollowButton
      username={userId}
      isFollowing={initialIsFollowing}
      isFollowRequested={initialIsRequested}
      isPrivate={isPrivate}
      followLabel={followLabel}
      outline
      onChange={onToggle}
    />
  )
}
